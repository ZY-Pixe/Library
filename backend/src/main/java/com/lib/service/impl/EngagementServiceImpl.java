package com.lib.service.impl;

import com.lib.common.BusinessException;
import com.lib.common.LoginUser;
import com.lib.service.EngagementService;
import com.lib.service.OperationsService;
import com.lib.service.StaffNoticeService;
import com.lib.service.WorkOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class EngagementServiceImpl implements EngagementService {
    private final JdbcTemplate jdbc;
    private final OperationsService operations;
    private final StaffNoticeService staffNotices;
    private final WorkOrderService work;

    public List<Map<String, Object>> notices() {
        return jdbc.queryForList("SELECT notice_id id,type,title,content,created_at createdAt,read_at readAt FROM user_notice WHERE user_id=? ORDER BY notice_id DESC LIMIT 100", LoginUser.require().getUserId());
    }

    public void readNotice(long id) { jdbc.update("UPDATE user_notice SET read_at=NOW() WHERE notice_id=? AND user_id=?", id, LoginUser.require().getUserId()); }
    public void readAllNotices() { jdbc.update("UPDATE user_notice SET read_at=NOW() WHERE user_id=? AND read_at IS NULL", LoginUser.require().getUserId()); }

    public List<Map<String, Object>> messages(String category, String status) {
        boolean staff = LoginUser.require().hasPermission("engagement:messages");
        StringBuilder sql = new StringBuilder("SELECT m.message_id id,m.sender_id senderId,u.username,m.recipient_role recipientRole,m.category,m.subject,m.content,m.status,m.created_at createdAt,m.reply,m.handled_at handledAt FROM student_message m JOIN `user` u ON u.user_id=m.sender_id WHERE 1=1");
        java.util.ArrayList<Object> args = new java.util.ArrayList<>();
        if (!staff) { sql.append(" AND m.sender_id=?"); args.add(LoginUser.require().getUserId()); }
        if (category != null && !category.isBlank()) { sql.append(" AND m.category=?"); args.add(category); }
        if (status != null && !status.isBlank()) { sql.append(" AND m.status=?"); args.add(status); }
        sql.append(" ORDER BY m.message_id DESC LIMIT 300");
        return jdbc.queryForList(sql.toString(), args.toArray());
    }

    @Transactional
    public void sendMessage(Map<String, String> body) {
        String category = body.get("category"), recipient = body.get("recipientRole"), subject = body.get("subject"), content = body.get("content");
        LoginUser sender=LoginUser.require();
        if(!sender.hasRole("student") && !sender.hasRole("teacher")) throw new BusinessException(403,"仅学生和教师可提交诉求");
        if (category == null || !"librarian".equals(recipient) || !List.of("suggestion", "complaint", "reservation", "facility", "other").contains(category)) throw new BusinessException(400, "消息分类或收件人无效");
        if (subject == null || subject.isBlank() || content == null || content.isBlank()) throw new BusinessException(400, "标题和内容不能为空");
        if (subject.trim().length() > 200 || content.trim().length() > 3000) throw new BusinessException(400, "标题或内容过长");
        jdbc.update("INSERT INTO student_message(sender_id,recipient_role,category,subject,content) VALUES(?,?,?,?,?)", LoginUser.require().getUserId(), recipient, category, subject.trim(), content.trim());
        staffNotices.sendToRole("librarian","收到学生教师留言", sender.getUsername() + " 提交了留言：" + subject.trim());
    }

    @Transactional
    public void reply(long id, String reply) {
        if (!LoginUser.require().hasRole("librarian") || !LoginUser.require().hasPermission("engagement:messages")) throw new BusinessException(403, "没有处理消息权限");
        if (reply == null || reply.isBlank()) throw new BusinessException(400, "回复内容不能为空");
        if (reply.trim().length() > 3000) throw new BusinessException(400, "回复内容过长");
        Map<String,Object> row = jdbc.queryForMap("SELECT sender_id,subject,recipient_role FROM student_message WHERE message_id=?", id);
        work.claim("message",id);
        jdbc.update("UPDATE student_message SET status='resolved',reply=?,handled_by=?,handled_at=NOW() WHERE message_id=?", reply.trim(), LoginUser.require().getUserId(), id);
        work.finished("message",id,reply.trim());
        String title = "管理员已回复：" + row.get("subject");
        notice(((Number)row.get("sender_id")).longValue(), "message", title.substring(0, Math.min(200, title.length())), reply.trim().substring(0, Math.min(1000, reply.trim().length())));
    }

    public List<Map<String, Object>> announcements() { return jdbc.queryForList("SELECT announcement_id id,title,content,published_at publishedAt FROM announcement WHERE active=1 ORDER BY announcement_id DESC LIMIT 30"); }

    @Transactional
    public void publish(Map<String, String> body) {
        if (!LoginUser.require().hasPermission("engagement:publish")) throw new BusinessException(403, "没有发布公告权限");
        String title=body.get("title"), content=body.get("content");
        if (title==null || title.isBlank() || content==null || content.isBlank()) throw new BusinessException(400, "公告标题和内容不能为空");
        if (title.trim().length()>200 || content.trim().length()>3000) throw new BusinessException(400, "公告标题或内容过长");
        jdbc.update("INSERT INTO announcement(title,content,publisher_id) VALUES(?,?,?)", title.trim(), content.trim(), LoginUser.require().getUserId());
        jdbc.update("INSERT INTO operation_audit(actor_id,action,detail) VALUES(?,'publish',?)", LoginUser.require().getUserId(), title.trim());
        jdbc.update("INSERT INTO user_notice(user_id,type,title,content) SELECT user_id,'announcement',?,? FROM `user` WHERE status=1", title.trim(), content.trim().substring(0, Math.min(content.trim().length(), 1000)));
    }

    public Map<String,Object> reputation() {
        long id=LoginUser.require().getUserId();
        jdbc.update("INSERT IGNORE INTO user_reputation(user_id) VALUES(?)", id);
        return jdbc.queryForMap("SELECT score,blacklisted_until blacklistedUntil,(blacklisted_until>NOW()) blacklisted FROM user_reputation WHERE user_id=?", id);
    }

    public void assertNotBlacklisted(long userId) {
        Integer blocked = jdbc.queryForObject("SELECT COUNT(*) FROM user_reputation WHERE user_id=? AND blacklisted_until>NOW()", Integer.class, userId);
        if (blocked != null && blocked > 0) throw new BusinessException(403, "账号处于预约黑名单中，暂时不能预约");
    }

    @Scheduled(fixedDelay = 30000)
    @Transactional
    public void processCheckInDeadlines() {
        operations.lockReservationQueue();
        Map<String,Object> rules=jdbc.queryForMap("SELECT checkin_minutes,penalty,blacklist_threshold,blacklist_days FROM operation_setting WHERE id=1");
        int minutes=((Number)rules.get("checkin_minutes")).intValue(), penalty=((Number)rules.get("penalty")).intValue();
        int threshold=((Number)rules.get("blacklist_threshold")).intValue(), days=((Number)rules.get("blacklist_days")).intValue();
        List<Map<String,Object>> expired = jdbc.queryForList("SELECT reservation_id,user_id,DATE_FORMAT(reserve_date,'%Y-%m-%d') reserveDate FROM reservation WHERE status=1 AND active_flag=1 AND checked_in_at IS NULL AND violation_processed=0 AND created_at <= TIMESTAMPADD(MINUTE,?,NOW())", -minutes);
        var releasedDates = new java.util.TreeSet<java.time.LocalDate>();
        for (Map<String,Object> row : expired) {
            long reservationId=((Number)row.get("reservation_id")).longValue(), userId=((Number)row.get("user_id")).longValue();
            int changed=jdbc.update("UPDATE reservation SET status=4,active_flag=NULL,violation_processed=1 WHERE reservation_id=? AND status=1 AND active_flag=1 AND checked_in_at IS NULL", reservationId);
            if (changed==0) continue;
            jdbc.update("INSERT IGNORE INTO user_reputation(user_id) VALUES(?)", userId);
            jdbc.update("UPDATE user_reputation SET blacklisted_until=IF(GREATEST(0,score-?)<?,TIMESTAMPADD(DAY,?,NOW()),blacklisted_until),score=GREATEST(0,score-?) WHERE user_id=?",penalty,threshold,days,penalty,userId);
            notice(userId,"violation","预约违约","预约未在"+minutes+"分钟内签到，已扣除"+penalty+"分信誉分。");
            releasedDates.add(java.time.LocalDate.parse((String)row.get("reserveDate")));
        }
        releasedDates.forEach(operations::allocateWaitlist);
        List<Map<String,Object>> pending=jdbc.queryForList("SELECT reservation_id,user_id,FLOOR(TIMESTAMPDIFF(SECOND,created_at,NOW())/300) stage,CEIL(TIMESTAMPDIFF(SECOND,NOW(),TIMESTAMPADD(MINUTE,?,created_at))/60) remaining FROM reservation WHERE status=1 AND active_flag=1 AND checked_in_at IS NULL AND created_at > TIMESTAMPADD(MINUTE,?,NOW()) AND TIMESTAMPDIFF(SECOND,created_at,NOW())>=300",minutes,-minutes);
        for(Map<String,Object> row:pending) {
            int inserted=jdbc.update("INSERT IGNORE INTO reservation_reminder(reservation_id,stage) VALUES(?,?)",row.get("reservation_id"),row.get("stage"));
            if(inserted>0) notice(((Number)row.get("user_id")).longValue(),"checkin","签到提醒","你的座位将在约"+Math.max(0,((Number)row.get("remaining")).longValue())+"分钟后失效，请尽快签到。");
        }
    }

    private void notice(long userId,String type,String title,String content) { jdbc.update("INSERT INTO user_notice(user_id,type,title,content) VALUES(?,?,?,?)",userId,type,title,content); }
}
