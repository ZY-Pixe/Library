package com.lib.service.impl;

import com.lib.common.BusinessException;
import com.lib.common.LoginUser;
import com.lib.common.PeriodUtil;
import com.lib.service.OperationsService;
import com.lib.service.StaffNoticeService;
import com.lib.service.WorkOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OperationsServiceImpl implements OperationsService {
    private final JdbcTemplate jdbc;
    private final StaffNoticeService staffNotices;
    private final WorkOrderService work;

    private boolean allowed(String permission) {
        return LoginUser.require().hasPermission(permission);
    }
    private void requirePermission(String permission) {
        if (!allowed(permission)) throw new BusinessException(403, "没有此操作权限");
    }
    private long uid() { return LoginUser.require().getUserId(); }
    private String text(Map<String,Object> b, String key, int max) {
        Object v = b.get(key);
        String s = v == null ? "" : v.toString().trim();
        if (s.isEmpty() || s.length() > max) throw new BusinessException(400, "参数无效：" + key);
        return s;
    }
    private long number(Map<String,Object> b, String key) {
        try {
            long n = Long.parseLong(text(b, key, 20));
            if (n < 1) throw new NumberFormatException();
            return n;
        } catch (NumberFormatException e) { throw new BusinessException(400, "数字参数无效：" + key); }
    }
    private int bounded(Map<String,Object> b, String key, int max) {
        long n = number(b, key);
        if (n > max) throw new BusinessException(400, "数值超出范围：" + key);
        return (int)n;
    }
    private void audit(String action, String detail) {
        jdbc.update("INSERT INTO operation_audit(actor_id,action,detail) VALUES(?,?,?)", uid(), action, detail);
    }
    private void notifyUser(long userId, String title, String content) {
        jdbc.update("INSERT INTO user_notice(user_id,type,title,content) VALUES(?,'operation',?,?)", userId, title, content);
    }
    @Override public Map<String,Object> rules() {
        return jdbc.queryForMap("SELECT checkin_minutes checkinMinutes,penalty,blacklist_threshold blacklistThreshold,blacklist_days blacklistDays,leave_minutes leaveMinutes FROM operation_setting WHERE id=1");
    }
    @Override public Map<String,Object> openingForBuilding(Long buildingId, LocalDate date) {
        if (buildingId == null || date == null) return Map.of();
        List<Map<String,Object>> rows = jdbc.queryForList(
                "SELECT closed,open_time openTime,close_time closeTime FROM opening_exception WHERE building_id=? AND open_date=?",
                buildingId,date);
        return rows.isEmpty() ? Map.of() : rows.get(0);
    }
    @Override public boolean checkOpening(Long seatId, LocalDate date, String period) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM seat s JOIN area a ON a.area_id=s.area_id JOIN floor f ON f.floor_id=a.floor_id JOIN opening_exception e ON e.building_id=f.building_id WHERE s.seat_id=? AND e.open_date=? AND e.closed=1", Integer.class, seatId, date);
        if (count != null && count > 0) throw new BusinessException(400, "当天闭馆，不能预约");
        List<Map<String,Object>> hours = jdbc.queryForList("SELECT e.open_time,e.close_time FROM seat s JOIN area a ON a.area_id=s.area_id JOIN floor f ON f.floor_id=a.floor_id JOIN opening_exception e ON e.building_id=f.building_id WHERE s.seat_id=? AND e.open_date=? AND e.closed=0",seatId,date);
        if (!hours.isEmpty()) {
            Object o=hours.get(0).get("open_time"), c=hours.get(0).get("close_time");
            java.time.LocalTime open=o==null?null:((java.sql.Time)o).toLocalTime();
            java.time.LocalTime close=c==null?null:((java.sql.Time)c).toLocalTime();
            if (!PeriodUtil.covers(period,open,close)) throw new BusinessException(400,"时段不在当天开放时间内");
        }
        return !hours.isEmpty();
    }
    @Override public List<Map<String,Object>> list(String resource) {
        long user = uid();
        return switch (resource) {
            case "board" -> jdbc.queryForList("SELECT s.seat_id seatId,s.seat_code seatCode,CASE WHEN b.status<>1 OR f.status<>1 OR a.status<>1 OR s.status=3 OR e.closed=1 THEN '关闭' WHEN s.status=2 THEN '维修中' WHEN CURTIME()<COALESCE(e.open_time,b.open_time,'08:00:00') OR CURTIME()>=COALESCE(e.close_time,b.close_time,'22:00:00') THEN '非开放时段' WHEN l.reservation_id IS NOT NULL THEN '暂离中' WHEN r.checked_in_at IS NOT NULL THEN '已签到' WHEN r.reservation_id IS NOT NULL THEN '已预约' ELSE '空闲' END status,b.building_name buildingName,f.floor_name floorName,a.area_name areaName FROM seat s JOIN area a ON a.area_id=s.area_id JOIN floor f ON f.floor_id=a.floor_id JOIN building b ON b.building_id=f.building_id LEFT JOIN opening_exception e ON e.building_id=b.building_id AND e.open_date=CURDATE() LEFT JOIN reservation r ON r.seat_id=s.seat_id AND r.active_flag=1 AND r.reserve_date=CURDATE() AND (r.period='allday' OR r.period=CASE WHEN CURTIME()<'12:00:00' THEN 'morning' WHEN CURTIME()<'18:00:00' THEN 'afternoon' ELSE 'evening' END) LEFT JOIN reservation_leave l ON l.reservation_id=r.reservation_id AND l.returned_at IS NULL AND l.until_at>NOW() WHERE s.deleted='1970-01-01 00:00:00.000' ORDER BY b.sort,f.sort,a.sort,s.row_num,s.col_letter LIMIT 2000");
            case "reports" -> { requirePermission("ops:reports"); yield jdbc.queryForList("SELECT reserve_date date,period,COUNT(*) total,SUM(status=4) violations,SUM(checked_in_at IS NOT NULL) checkins,SUM(status=3) completed FROM reservation GROUP BY reserve_date,period ORDER BY reserve_date DESC,period LIMIT 366"); }
            case "reputation" -> { requirePermission("ops:reputation"); yield jdbc.queryForList("SELECT u.user_id userId,u.username,COALESCE(r.score,100) score,r.blacklisted_until blacklistedUntil FROM `user` u LEFT JOIN user_reputation r ON r.user_id=u.user_id WHERE u.deleted='1970-01-01 00:00:00.000' ORDER BY score LIMIT 500"); }
            case "appeals" -> allowed("ops:appeals") ? jdbc.queryForList("SELECT a.id,a.user_id userId,u.username,a.reservation_id reservationId,a.reason,a.status,a.decision,a.created_at createdAt FROM violation_appeal a JOIN `user` u ON u.user_id=a.user_id ORDER BY a.id DESC LIMIT 300") : jdbc.queryForList("SELECT id,reservation_id reservationId,reason,status,decision,created_at createdAt FROM violation_appeal WHERE user_id=? ORDER BY id DESC LIMIT 300", user);
            case "violations" -> jdbc.queryForList("SELECT r.reservation_id reservationId,s.seat_code seatCode,r.reserve_date reserveDate,r.period,r.status,a.id appealId,a.status appealStatus FROM reservation r JOIN seat s ON s.seat_id=r.seat_id LEFT JOIN violation_appeal a ON a.reservation_id=r.reservation_id WHERE r.user_id=? AND r.status=4 ORDER BY r.reservation_id DESC LIMIT 300", user);
            case "repair-reservations" -> jdbc.queryForList("SELECT r.reservation_id reservationId,r.seat_id seatId,s.seat_code seatCode,b.building_name buildingName,f.floor_name floorName,a.area_name areaName,r.reserve_date reserveDate,r.period,r.status FROM reservation r JOIN seat s ON s.seat_id=r.seat_id JOIN area a ON a.area_id=s.area_id JOIN floor f ON f.floor_id=a.floor_id JOIN building b ON b.building_id=f.building_id WHERE r.user_id=? ORDER BY (r.status=1 AND r.active_flag=1) DESC,r.reservation_id DESC LIMIT 50",user);
            case "waitlist" -> jdbc.queryForList("""
                SELECT w.id,w.seat_id seatId,
                  CASE WHEN w.seat_id=0 THEN '全局候补' ELSE s.seat_code END requestedSeat,
                  assigned.seat_code assignedSeat,DATE_FORMAT(w.reserve_date,'%Y-%m-%d') reserveDate,
                  w.status,w.reservation_id reservationId
                FROM reservation_waitlist w LEFT JOIN seat s ON s.seat_id=w.seat_id
                LEFT JOIN seat assigned ON assigned.seat_id=w.assigned_seat_id
                WHERE w.user_id=? ORDER BY w.created_at DESC,w.id DESC LIMIT 300
                """,user);
            case "repairs" -> allowed("ops:repairs") ? jdbc.queryForList("SELECT r.id,r.reservation_id reservationId,r.seat_id seatId,s.seat_code seatCode,u.username,r.description,r.status,r.resolution,r.created_at createdAt FROM seat_repair r JOIN seat s ON s.seat_id=r.seat_id JOIN `user` u ON u.user_id=r.user_id ORDER BY r.id DESC LIMIT 300") : jdbc.queryForList("SELECT r.id,r.reservation_id reservationId,s.seat_code seatCode,r.description,r.status,r.resolution,r.created_at createdAt FROM seat_repair r JOIN seat s ON s.seat_id=r.seat_id WHERE r.user_id=? ORDER BY r.id DESC LIMIT 300", user);
            case "calendar" -> { requirePermission("ops:calendar"); yield jdbc.queryForList("SELECT e.building_id buildingId,b.building_name buildingName,e.open_date openDate,e.closed,e.open_time openTime,e.close_time closeTime,e.reason FROM opening_exception e JOIN building b ON b.building_id=e.building_id ORDER BY e.open_date DESC LIMIT 300"); }
            case "buildings" -> { requirePermission("ops:calendar"); yield jdbc.queryForList("SELECT building_id id,building_name name FROM building WHERE deleted='1970-01-01 00:00:00.000' ORDER BY sort"); }
            case "audit" -> { requirePermission("ops:audit"); yield jdbc.queryForList("SELECT a.id,u.username,a.action,a.detail,a.created_at createdAt FROM operation_audit a JOIN `user` u ON u.user_id=a.actor_id ORDER BY a.id DESC LIMIT 500"); }
            default -> throw new BusinessException(404, "未知资源");
        };
    }
    @Override @Transactional(isolation = Isolation.READ_COMMITTED) public Map<String,Object> act(String action, Map<String,Object> b) {
        long user = uid();
        if (List.of("unwait","checkout","assisted-checkout").contains(action)) lockReservationQueue();
        switch (action) {
            case "qr" -> {
                requirePermission("ops:qr"); long seat = number(b,"seatId");
                Integer n=jdbc.queryForObject("SELECT COUNT(*) FROM seat WHERE seat_id=? AND deleted='1970-01-01 00:00:00.000'",Integer.class,seat);
                if (n == null || n == 0) throw new BusinessException(404,"座位不存在");
                String token=UUID.randomUUID().toString();
                jdbc.update("INSERT INTO seat_qr(seat_id,token) VALUES(?,?) ON DUPLICATE KEY UPDATE token=VALUES(token)",seat,token);
                audit(action,"座位 " + seat); return Map.of("token",token);
            }
            case "checkin" -> {
                long id=number(b,"reservationId"); String token=text(b,"token",64);
                int n=jdbc.update("UPDATE reservation r JOIN seat_qr q ON q.seat_id=r.seat_id JOIN operation_setting s ON s.id=1 SET r.checked_in_at=NOW() WHERE r.reservation_id=? AND r.user_id=? AND q.token=? AND r.status=1 AND r.active_flag=1 AND r.checked_in_at IS NULL AND r.created_at >= TIMESTAMPADD(MINUTE,-s.checkin_minutes,NOW())",id,user,token);
                if (n==0) throw new BusinessException(400,"二维码无效或签到已超时");
                audit(action,"预约 " + id);
            }
            case "assisted-checkin" -> {
                if (!LoginUser.require().hasRole("librarian")) throw new BusinessException(403,"仅图书管理员可代签到");
                requirePermission("ops:assistedCheckin");
                long id=number(b,"reservationId");
                int n=jdbc.update("""
                    UPDATE reservation r JOIN operation_setting s ON s.id=1
                    SET r.checked_in_at=NOW()
                    WHERE r.reservation_id=? AND r.status=1 AND r.active_flag=1
                      AND r.checked_in_at IS NULL
                      AND r.created_at >= TIMESTAMPADD(MINUTE,-s.checkin_minutes,NOW())
                      AND EXISTS (
                        SELECT 1 FROM user_role ur JOIN role ro ON ro.role_id=ur.role_id
                        JOIN `user` u ON u.user_id=ur.user_id
                        WHERE ur.user_id=r.user_id AND ro.role_code IN ('student','teacher')
                          AND ur.deleted='1970-01-01 00:00:00.000'
                          AND ro.deleted='1970-01-01 00:00:00.000' AND ro.status=1
                          AND u.deleted='1970-01-01 00:00:00.000' AND u.status=1
                      )
                    """,id);
                if(n==0) throw new BusinessException(400,"预约不存在、已签到、已超时或预约人不是学生教师");
                audit(action,"代签到预约 " + id);
                Long target=jdbc.queryForObject("SELECT user_id FROM reservation WHERE reservation_id=?",Long.class,id);
                notifyUser(target,"预约已签到","图书管理员已为你的座位预约完成签到。");
            }
            case "assisted-checkout" -> {
                if (!LoginUser.require().hasRole("librarian")) throw new BusinessException(403,"仅图书管理员可代签退");
                requirePermission("ops:assistedCheckout");
                long id=number(b,"reservationId");
                int n=jdbc.update("""
                    UPDATE reservation r
                    SET r.status=3,r.active_flag=NULL
                    WHERE r.reservation_id=? AND r.status=1 AND r.active_flag=1
                      AND r.checked_in_at IS NOT NULL
                      AND EXISTS (
                        SELECT 1 FROM user_role ur JOIN role ro ON ro.role_id=ur.role_id
                        JOIN `user` u ON u.user_id=ur.user_id
                        WHERE ur.user_id=r.user_id AND ro.role_code IN ('student','teacher')
                          AND ur.deleted='1970-01-01 00:00:00.000'
                          AND ro.deleted='1970-01-01 00:00:00.000' AND ro.status=1
                          AND u.deleted='1970-01-01 00:00:00.000' AND u.status=1
                      )
                    """,id);
                if(n==0) throw new BusinessException(400,"预约不存在、尚未签到或座位已释放");
                audit(action,"代签退预约 " + id);
                Long target=jdbc.queryForObject("SELECT user_id FROM reservation WHERE reservation_id=?",Long.class,id);
                notifyUser(target,"预约已签退","图书管理员已为你签退，座位已释放。");
                notifyReleasedReservation(id);
            }
            case "checkout" -> {
                long id=number(b,"reservationId");
                int n=jdbc.update("UPDATE reservation SET status=3,active_flag=NULL WHERE reservation_id=? AND user_id=? AND status=1 AND checked_in_at IS NOT NULL",id,user);
                if(n==0) throw new BusinessException(400,"无法签退");
                audit(action,"预约 " + id);
                notifyReleasedReservation(id);
            }
            case "leave" -> {
                long id=number(b,"reservationId");
                int n=jdbc.update("INSERT INTO reservation_leave(reservation_id,until_at) SELECT r.reservation_id,TIMESTAMPADD(MINUTE,s.leave_minutes,NOW()) FROM reservation r JOIN operation_setting s ON s.id=1 WHERE r.reservation_id=? AND r.user_id=? AND r.status=1 AND r.checked_in_at IS NOT NULL ON DUPLICATE KEY UPDATE until_at=IF(returned_at IS NULL,until_at,VALUES(until_at)),returned_at=NULL",id,user);
                if(n==0) throw new BusinessException(400,"无法暂离");
                audit(action,"预约 " + id);
            }
            case "return" -> {
                int n=jdbc.update("UPDATE reservation_leave l JOIN reservation r ON r.reservation_id=l.reservation_id SET l.returned_at=NOW() WHERE l.reservation_id=? AND r.user_id=? AND r.status=1 AND l.returned_at IS NULL AND l.until_at>NOW()",number(b,"reservationId"),user);
                if(n==0) throw new BusinessException(400,"暂离已结束或超时");
            }
            case "wait", "wait-global" -> {
                LocalDate date;
                try { date=LocalDate.parse(text(b,"date",10)); }
                catch(Exception e) { throw new BusinessException(400,"日期无效"); }
                if(date.isBefore(LocalDate.now())) throw new BusinessException(400,"不能候补过去的日期");
                long seat=action.equals("wait-global") ? 0 : number(b,"seatId");
                if(!LoginUser.require().hasPermission("reservation:create"))
                    throw new BusinessException(403,"没有预约权限");
                boolean allocate = lockBooking(seat, date, user, true);
                if (Boolean.TRUE.equals(jdbc.queryForObject("""
                        SELECT EXISTS(SELECT 1 FROM user_reputation WHERE user_id=? AND blacklisted_until>NOW())
                        """, Boolean.class, user))) {
                    throw new BusinessException(403,"账号处于预约黑名单中，暂时不能候补");
                }
                if(!seatOpen(seat,date))
                    throw new BusinessException(400,"该座位当天不可用");
                Integer active=jdbc.queryForObject("SELECT COUNT(*) FROM reservation WHERE user_id=? AND active_flag=1",Integer.class,user);
                if(active!=null && active>0) throw new BusinessException(400,"已有有效预约，请先取消或签退");
                jdbc.update("""
                    INSERT INTO reservation_waitlist(user_id,seat_id,reserve_date,period) VALUES(?,?,?,'allday')
                    ON DUPLICATE KEY UPDATE
                      created_at=IF(status IN ('waiting','notified'),created_at,NOW(6)),
                      assigned_seat_id=IF(status IN ('waiting','notified'),assigned_seat_id,NULL),
                      reservation_id=IF(status IN ('waiting','notified'),reservation_id,NULL),
                      status=IF(status IN ('waiting','notified'),status,'waiting')
                    """,user,seat,date);
                if (allocate) assignWaitingUsers(date);
                String status=jdbc.queryForObject("SELECT status FROM reservation_waitlist WHERE user_id=? AND seat_id=? AND reserve_date=? AND period='allday'",String.class,user,seat,date);
                return Map.of("status",status);
            }
            case "unwait" -> {
                long id=number(b,"id");
                int changed=jdbc.update("UPDATE reservation_waitlist SET status='cancelled' WHERE id=? AND user_id=? AND status IN ('waiting','notified')",id,user);
                if (changed == 0) throw new BusinessException(409,"候补状态已变化，请查看我的预约和候补记录");
            }
            case "appeal" -> {
                long id=number(b,"reservationId");
                Integer existing=jdbc.queryForObject("SELECT COUNT(*) FROM violation_appeal WHERE reservation_id=? AND user_id=?",Integer.class,id,user);
                if(existing!=null && existing>0) throw new BusinessException(409,"该违约记录已提交申诉");
                int n;
                try {
                    n=jdbc.update("INSERT INTO violation_appeal(user_id,reservation_id,reason) SELECT user_id,reservation_id,? FROM reservation WHERE reservation_id=? AND user_id=? AND status=4",text(b,"reason",2000),id,user);
                } catch(org.springframework.dao.DuplicateKeyException e) {
                    throw new BusinessException(409,"该违约记录已提交申诉");
                }
                if(n==0) throw new BusinessException(400,"违约记录不存在");
                staffNotices.sendToRole("librarian","收到违约申诉",LoginUser.require().getUsername()+" 提交了预约 "+id+" 的申诉。");
            }
            case "decide" -> {
                requirePermission("ops:appeals"); long id=number(b,"id"); String decision=text(b,"decision",2000), result=text(b,"result",20);
                if(!List.of("approved","rejected").contains(result)) throw new BusinessException(400,"审核结果无效");
                work.claim("appeal",id);
                Map<String,Object> a=jdbc.queryForMap("SELECT user_id FROM violation_appeal WHERE id=? FOR UPDATE",id);
                jdbc.update("UPDATE violation_appeal SET status=?,decision=?,handled_by=? WHERE id=?",result,decision,user,id);
                work.finished("appeal",id,result+"："+decision);
                long target=((Number)a.get("user_id")).longValue();
                if(result.equals("approved")) jdbc.update("UPDATE user_reputation SET score=LEAST(100,score+(SELECT penalty FROM operation_setting WHERE id=1)),blacklisted_until=NULL WHERE user_id=?",target);
                notifyUser(target,"申诉结果",decision); audit(action,"申诉 " + id + " " + result);
            }
            case "reputation" -> {
                requirePermission("ops:reputation"); long target=number(b,"userId"); int score;
                try { score=Integer.parseInt(String.valueOf(b.get("score"))); } catch(Exception e) { throw new BusinessException(400,"信誉分无效"); }
                if(score<0 || score>100) throw new BusinessException(400,"信誉分必须在 0 到 100 之间");
                jdbc.update("INSERT INTO user_reputation(user_id,score) VALUES(?,?) ON DUPLICATE KEY UPDATE score=VALUES(score),blacklisted_until=NULL",target,score);
                String reason=text(b,"reason",500); audit(action,"用户 " + target + " " + reason); notifyUser(target,"信誉调整",reason);
            }
            case "rules" -> {
                requirePermission("ops:rules");
                jdbc.update("UPDATE operation_setting SET checkin_minutes=?,penalty=?,blacklist_threshold=?,blacklist_days=?,leave_minutes=? WHERE id=1",bounded(b,"checkinMinutes",1440),bounded(b,"penalty",100),bounded(b,"blacklistThreshold",100),bounded(b,"blacklistDays",365),bounded(b,"leaveMinutes",1440));
                audit(action,"更新预约规则");
            }
            case "repair" -> {
                long reservation=number(b,"reservationId");
                List<Map<String,Object>> matches=jdbc.queryForList("SELECT r.seat_id,s.seat_code FROM reservation r JOIN seat s ON s.seat_id=r.seat_id WHERE r.reservation_id=? AND r.user_id=? AND r.deleted='1970-01-01 00:00:00.000'",reservation,user);
                if(matches.isEmpty()) throw new BusinessException(403,"请选择自己的预约记录");
                Map<String,Object> match=matches.get(0);
                jdbc.update("INSERT INTO seat_repair(user_id,seat_id,reservation_id,description) VALUES(?,?,?,?)",user,match.get("seat_id"),reservation,text(b,"description",2000));
                staffNotices.sendToRole("librarian","收到座位维修申报",LoginUser.require().getUsername()+" 申报了座位 "+match.get("seat_code")+" 的故障，请前往诉求工作台查看。");
            }
            case "resolve-repair" -> {
                requirePermission("ops:repairs"); long id=number(b,"id"); String resolution=text(b,"resolution",2000);
                work.claim("repair",id);
                Map<String,Object> repair=jdbc.queryForMap("SELECT seat_id FROM seat_repair WHERE id=? FOR UPDATE",id);
                if(b.get("seatStatus")!=null) {
                    int status=bounded(b,"seatStatus",3);
                    jdbc.update("UPDATE seat SET status=? WHERE seat_id=?",status,repair.get("seat_id"));
                }
                jdbc.update("UPDATE seat_repair SET status='resolved',resolution=?,handled_at=NOW() WHERE id=?",resolution,id);
                work.finished("repair",id,resolution);
                audit(action,"维修 " + id); 
            }
            case "calendar" -> {
                requirePermission("ops:calendar"); long building=number(b,"buildingId"); String date=text(b,"date",10);
                try { LocalDate.parse(date); } catch(Exception e) { throw new BusinessException(400,"日期无效"); }
                boolean closed=Boolean.parseBoolean(String.valueOf(b.get("closed")));
                String open=closed?null:text(b,"openTime",8), close=closed?null:text(b,"closeTime",8);
                if(!closed && open.compareTo(close)>=0) throw new BusinessException(400,"开放时间必须早于关闭时间");
                jdbc.update("INSERT INTO opening_exception(building_id,open_date,closed,open_time,close_time,reason) VALUES(?,?,?,?,?,?) ON DUPLICATE KEY UPDATE closed=VALUES(closed),open_time=VALUES(open_time),close_time=VALUES(close_time),reason=VALUES(reason)",building,date,closed,open,close,text(b,"reason",200));
                audit(action,"楼栋 " + building + " " + date);
            }
            case "delete-calendar" -> {
                requirePermission("ops:calendar"); jdbc.update("DELETE FROM opening_exception WHERE building_id=? AND open_date=?",number(b,"buildingId"),text(b,"date",10)); audit(action,"删除开放时间例外");
            }
            case "announcement" -> {
                requirePermission("engagement:publish"); long id=number(b,"id");
                if(Boolean.parseBoolean(String.valueOf(b.get("withdraw")))) jdbc.update("UPDATE announcement SET active=0 WHERE announcement_id=?",id);
                else jdbc.update("UPDATE announcement SET title=?,content=? WHERE announcement_id=? AND active=1",text(b,"title",200),text(b,"content",1000),id);
                audit(action,"公告 " + id);
            }
            default -> throw new BusinessException(404,"未知操作");
        }
        return Map.of("ok",true);
    }
    private static final String RESERVATION_SPACE = """
             reservation r JOIN seat s ON s.seat_id=r.seat_id
            JOIN area a ON a.area_id=s.area_id JOIN floor f ON f.floor_id=a.floor_id
            JOIN building b ON b.building_id=f.building_id
            LEFT JOIN opening_exception e ON e.building_id=b.building_id AND e.open_date=r.reserve_date
            """;
    private static final String ENDED = """
            WHERE r.status=1 AND r.active_flag=1 AND r.checked_in_at IS NOT NULL
              AND (r.reserve_date<CURDATE() OR (r.reserve_date=CURDATE() AND
                CURTIME()>=LEAST(CASE r.period WHEN 'morning' THEN '12:00:00'
                  WHEN 'afternoon' THEN '18:00:00' ELSE '23:59:59' END,
                  COALESCE(e.close_time,b.close_time,'22:00:00'))))
            """;

    @Override @Transactional
    public void finishEndedReservations() {
        if (Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM " + RESERVATION_SPACE + ENDED + ")", Boolean.class))) {
            lockReservationQueue();
            closeEndedReservations();
        }
    }

    private void closeEndedReservations() {
        jdbc.update("UPDATE " + RESERVATION_SPACE + " SET r.status=3,r.active_flag=NULL " + ENDED);
    }

    @Override @Transactional(propagation = Propagation.MANDATORY)
    public void cancelOtherWaitlists(Long userId) {
        // 已持有用户锁或队列独占锁，按主键更新，避免锁住其他用户的候补。
        List<Long> pending = jdbc.queryForList("""
                SELECT id FROM reservation_waitlist
                WHERE user_id=? AND status IN ('waiting','notified') ORDER BY id
                """, Long.class, userId);
        if (pending.isEmpty()) return;
        jdbc.batchUpdate("""
                UPDATE reservation_waitlist SET status='cancelled'
                WHERE id=? AND user_id=? AND status IN ('waiting','notified')
                """, pending, 100, (statement, id) -> {
            statement.setLong(1, id);
            statement.setLong(2, userId);
        });
    }

    @Override @Transactional(propagation = Propagation.MANDATORY)
    public void lockReservationQueue() {
        jdbc.queryForObject("SELECT id FROM operation_setting WHERE id=1 FOR UPDATE",Integer.class);
    }

    @Override @Transactional(propagation = Propagation.MANDATORY)
    public void prepareReservation(Long seatId, LocalDate date, Long userId) {
        if (lockBooking(seatId, date, userId, false)) assignWaitingUsers(date);
    }

    // 先选锁模式，避免共享锁升级。排队分配和释放需独占，普通请求按座位、用户的顺序加锁。
    private boolean lockBooking(long seat, LocalDate date, long user, boolean joining) {
        boolean needsAllocation = seat == 0 || ((joining || hasWaitlist(seat, date)) && !occupied(seat, date));
        boolean ended = Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS(SELECT 1 FROM " + RESERVATION_SPACE + ENDED + " AND r.user_id=?)",
                Boolean.class, user));
        if (needsAllocation || ended) {
            lockReservationQueue();
            if (ended) closeEndedReservations();
            return true;
        }

        jdbc.queryForObject("SELECT id FROM operation_setting WHERE id=1 FOR SHARE", Integer.class);
        jdbc.queryForList("SELECT seat_id FROM seat WHERE seat_id=? FOR UPDATE", Long.class, seat);
        jdbc.queryForList("SELECT user_id FROM `user` WHERE user_id=? FOR UPDATE", Long.class, user);
        // 预查只用于选锁，等锁期间发生的释放必须重新核实。
        if (joining && !occupied(seat, date)) {
            throw new BusinessException(409, "座位已释放，请刷新后直接预约");
        }
        return false;
    }

    private boolean occupied(long seat, LocalDate date) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM reservation WHERE seat_id=? AND reserve_date=? AND active_flag=1)
                """, Boolean.class, seat, date));
    }

    private void notifyReleasedReservation(long id) {
        String date=jdbc.queryForObject("SELECT DATE_FORMAT(reserve_date,'%Y-%m-%d') FROM reservation WHERE reservation_id=?",String.class,id);
        if(date!=null) allocateWaitlist(LocalDate.parse(date));
    }

    private boolean seatOpen(long seatId, LocalDate date) {
        Integer n=jdbc.queryForObject("""
            SELECT COUNT(*) FROM seat s JOIN area a ON a.area_id=s.area_id
            JOIN floor f ON f.floor_id=a.floor_id JOIN building b ON b.building_id=f.building_id
            LEFT JOIN opening_exception e ON e.building_id=b.building_id AND e.open_date=?
            WHERE (?=0 OR s.seat_id=?) AND s.status=1 AND a.status=1 AND f.status=1 AND b.status=1
              AND s.deleted='1970-01-01 00:00:00.000' AND a.deleted='1970-01-01 00:00:00.000'
              AND f.deleted='1970-01-01 00:00:00.000' AND b.deleted='1970-01-01 00:00:00.000'
              AND COALESCE(e.closed,0)=0
              AND COALESCE(e.open_time,b.open_time,'08:00:00')<COALESCE(e.close_time,b.close_time,'22:00:00')
              AND (? > CURDATE() OR (?=CURDATE() AND CURTIME()<COALESCE(e.close_time,b.close_time,'22:00:00')))
            """,Integer.class,date,seatId,seatId,date,date);
        return n!=null && n>0;
    }

    private List<Map<String,Object>> availableSeats(LocalDate date) {
        return jdbc.queryForList("""
            SELECT s.seat_id seatId,s.seat_code seatCode FROM seat s
            JOIN area a ON a.area_id=s.area_id JOIN floor f ON f.floor_id=a.floor_id
            JOIN building b ON b.building_id=f.building_id
            LEFT JOIN opening_exception e ON e.building_id=b.building_id AND e.open_date=?
            WHERE s.status=1 AND a.status=1 AND f.status=1 AND b.status=1
              AND s.deleted='1970-01-01 00:00:00.000' AND a.deleted='1970-01-01 00:00:00.000'
              AND f.deleted='1970-01-01 00:00:00.000' AND b.deleted='1970-01-01 00:00:00.000'
              AND COALESCE(e.closed,0)=0
              AND COALESCE(e.open_time,b.open_time,'08:00:00')<COALESCE(e.close_time,b.close_time,'22:00:00')
              AND (? > CURDATE() OR (?=CURDATE() AND CURTIME()<COALESCE(e.close_time,b.close_time,'22:00:00')))
              AND NOT EXISTS(SELECT 1 FROM reservation r WHERE r.seat_id=s.seat_id
                AND r.reserve_date=? AND r.active_flag=1)
            ORDER BY b.sort,f.sort,a.sort,s.row_num,s.col_letter,s.seat_id
            """,date,date,date,date);
    }

    @Override @Transactional
    public void allocateWaitlist(LocalDate date) {
        lockReservationQueue();
        if(date==null || date.isBefore(LocalDate.now())) return;
        assignWaitingUsers(date);
    }

    // 调用者持有独占锁，单座和全局候补共同按入队时间匹配。
    private void assignWaitingUsers(LocalDate date) {
        if (!Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM reservation_waitlist
                WHERE reserve_date=? AND status IN ('waiting','notified'))
                """, Boolean.class, date))) return;

        // 满座时不必为每个新加入的全局候补重新核查整个队列。
        Map<Long,String> free = new LinkedHashMap<>();
        for (Map<String,Object> seat : availableSeats(date)) {
            free.put(((Number)seat.get("seatId")).longValue(), (String)seat.get("seatCode"));
        }
        if (free.isEmpty()) return;

        List<Map<String,Object>> queue=jdbc.queryForList("""
                SELECT w.id,w.user_id userId,w.seat_id seatId,u.username
                FROM reservation_waitlist w
                LEFT JOIN `user` u ON u.user_id=w.user_id AND u.status=1
                  AND u.deleted='1970-01-01 00:00:00.000'
                  AND EXISTS(SELECT 1 FROM user_role ur JOIN role ro ON ro.role_id=ur.role_id
                    WHERE ur.user_id=u.user_id AND ro.role_code IN ('student','teacher','librarian')
                      AND EXISTS(SELECT 1 FROM role_permission rp JOIN permission p ON p.permission_id=rp.permission_id
                        WHERE rp.role_id=ro.role_id AND p.permission_code IN ('reservation:create','*:*:*')
                          AND rp.deleted='1970-01-01 00:00:00.000' AND p.deleted='1970-01-01 00:00:00.000' AND p.status=1)
                      AND ur.deleted='1970-01-01 00:00:00.000' AND ro.deleted='1970-01-01 00:00:00.000' AND ro.status=1)
                  AND NOT EXISTS(SELECT 1 FROM user_reputation p WHERE p.user_id=u.user_id AND p.blacklisted_until>NOW())
                  AND NOT EXISTS(SELECT 1 FROM reservation r WHERE r.user_id=u.user_id AND r.active_flag=1)
                WHERE w.reserve_date=? AND w.status IN ('waiting','notified')
                ORDER BY w.created_at,w.id
                """,date);
        java.util.Set<Long> allocatedUsers=new java.util.HashSet<>();
        for(Map<String,Object> entry:queue) {
            long id=((Number)entry.get("id")).longValue();
            long user=((Number)entry.get("userId")).longValue();
            long requested=((Number)entry.get("seatId")).longValue();
            if(allocatedUsers.contains(user)) continue;
            if(entry.get("username")==null) {
                jdbc.update("UPDATE reservation_waitlist SET status='cancelled' WHERE id=?",id);
                notifyUser(user,"候补已结束","账号不可预约或已有有效预约，候补已取消。");
                continue;
            }
            if (free.isEmpty()) break;
            long seat = requested == 0 ? free.keySet().iterator().next() : requested;
            String code = free.remove(seat);
            if (code == null) continue;
            jdbc.update("INSERT INTO reservation(seat_id,user_id,username,reserve_date,period,status,active_flag) VALUES(?,?,?,?,'allday',1,1)",
                    seat,user,entry.get("username"),date);
            Long reservation=jdbc.queryForObject("SELECT LAST_INSERT_ID()",Long.class);
            jdbc.update("UPDATE reservation_waitlist SET status='claimed',assigned_seat_id=?,reservation_id=? WHERE id=?",seat,reservation,id);
            cancelOtherWaitlists(user);
            allocatedUsers.add(user);
            notifyUser(user,"候补预约成功","已为你预约 "+code+"（"+date+"），请按时签到。");
        }
    }

    private boolean hasWaitlist(long seat, LocalDate date) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
            SELECT EXISTS(SELECT 1 FROM reservation_waitlist
            WHERE reserve_date=? AND seat_id IN (0,?) AND status IN ('waiting','notified'))
            """,Boolean.class,date,seat));
    }

    @Override public void checkWaitlistAccess(Long seatId, LocalDate date) {
        if (hasWaitlist(seatId,date)) throw new BusinessException(409,"该座位有候补请求，请等待系统分配");
    }

    @Override @Scheduled(fixedDelay=30000) @Transactional public void processOperations() {
        lockReservationQueue();
        closeEndedReservations();
        jdbc.update("UPDATE reservation SET active_flag=NULL WHERE active_flag=1 AND status IN (2,3)");
        List<Map<String,Object>> expired=jdbc.queryForList("SELECT l.reservation_id id,r.user_id userId FROM reservation_leave l JOIN reservation r ON r.reservation_id=l.reservation_id WHERE l.returned_at IS NULL AND l.until_at<=NOW() AND r.status=1");
        for(Map<String,Object> r:expired) {
            int n=jdbc.update("UPDATE reservation SET status=3,active_flag=NULL WHERE reservation_id=? AND status=1 AND active_flag=1",r.get("id"));
            if(n>0) notifyUser(((Number)r.get("userId")).longValue(),"暂离超时","暂离时间已结束，座位已释放。");
        }
        jdbc.update("UPDATE reservation_waitlist SET status='expired' WHERE status IN ('waiting','notified') AND reserve_date<CURDATE()");
        List<String> dates=jdbc.queryForList("""
            SELECT DISTINCT DATE_FORMAT(reserve_date,'%Y-%m-%d') FROM reservation_waitlist
            WHERE status IN ('waiting','notified') AND reserve_date>=CURDATE() ORDER BY 1
            """,String.class);
        for(String date:dates) assignWaitingUsers(LocalDate.parse(date));
    }
}
