package com.lib.service.impl;

import com.lib.service.StaffNoticeService;
import com.lib.service.WorkOrderService;

import com.lib.common.BusinessException;
import com.lib.common.LoginUser;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class WorkOrderServiceImpl implements WorkOrderService {
    private final JdbcTemplate jdbc;
    private final StaffNoticeService notices;
    private record Source(String table, String key, String permission) {}
    private Source source(String kind) {
        return switch(kind) {
            case "message" -> new Source("student_message","message_id","engagement:messages");
            case "repair" -> new Source("seat_repair","id","ops:repairs");
            case "appeal" -> new Source("violation_appeal","id","ops:appeals");
            default -> throw new BusinessException(400,"诉求类型无效");
        };
    }
    private long uid() { return LoginUser.require().getUserId(); }
    private boolean librarian() { return LoginUser.require().hasRole("librarian"); }
    private boolean supervisor() { return LoginUser.require().hasRole("super_admin"); }
    private void handler(String kind) {
        if(!librarian() || !LoginUser.require().hasPermission(source(kind).permission()))
            throw new BusinessException(403,"仅有权限的图书管理员可处理诉求");
    }
    private void event(String kind,long id,String action,String note) {
        jdbc.update("INSERT INTO work_event(kind,item_id,actor_id,action,note) VALUES(?,?,?,?,?)",kind,id,uid(),action,note);
    }
    private String note(String value) {
        if(value==null || value.isBlank() || value.trim().length()>3000) throw new BusinessException(400,"请填写不超过3000字的内容");
        return value.trim();
    }
    // Called inside the transaction that changes the underlying request.
    @Override
    @Transactional
    public void claim(String kind,long id) {
        handler(kind); Source s=source(kind);
        List<Map<String,Object>> rows=jdbc.queryForList("SELECT status,handled_by FROM "+s.table()+" WHERE "+s.key()+"=? FOR UPDATE",id);
        if(rows.isEmpty()) throw new BusinessException(404,"诉求不存在");
        Map<String,Object> row=rows.get(0);
        Object owner=row.get("handled_by"); String status=String.valueOf(row.get("status"));
        if("processing".equals(status) && owner instanceof Number n && n.longValue()==uid()) return;
        if(!"open".equals(status)) throw new BusinessException(409,"诉求已处理或已由其他管理员受理");
        jdbc.update("UPDATE "+s.table()+" SET status='processing',handled_by=? WHERE "+s.key()+"=?",uid(),id);
        event(kind,id,"claim","已受理");
    }
    @Override
    @Transactional
    public void progress(String kind,long id,String content) {
        String text=note(content); claim(kind,id); event(kind,id,"progress",text);
    }
    @Override
    public void finished(String kind,long id,String content) { event(kind,id,"finish",note(content)); }

    @Override
    public Map<String,Object> list(String scope,int page,int size,String kind) {
        if(!librarian() && !supervisor()) throw new BusinessException(403,"没有诉求工作台权限");
        String union="""
            SELECT 'message' kind,message_id id,sender_id senderId,subject title,content,status,handled_by handlerId,created_at createdAt,reply outcome FROM student_message
            UNION ALL SELECT 'repair',id,user_id,CONCAT('座位维修 ',seat_id),description,status,handled_by,created_at,resolution FROM seat_repair
            UNION ALL SELECT 'appeal',id,user_id,CONCAT('预约申诉 ',reservation_id),reason,status,handled_by,created_at,decision FROM violation_appeal
            """;
        String filter=" WHERE 1=1"; java.util.ArrayList<Object> args=new java.util.ArrayList<>();
        if(!supervisor()) {
            java.util.List<String> kinds=java.util.List.of("message","repair","appeal").stream()
                .filter(k->LoginUser.require().hasPermission(source(k).permission())).toList();
            if(kinds.isEmpty()) return Map.of("rows",List.of(),"total",0);
            filter+=" AND q.kind IN ("+String.join(",",java.util.Collections.nCopies(kinds.size(),"?"))+")";
            args.addAll(kinds);
            filter+="history".equals(scope) ? " AND q.handlerId=?" :
                " AND (q.status='open' OR (q.status='processing' AND q.handlerId=?))";
            args.add(uid());
        }
        if(kind!=null && !kind.isBlank()) {
            source(kind);
            filter+=" AND q.kind=?";
            args.add(kind);
        }
        String from=" FROM ("+union+") q"+filter;
        Long total=jdbc.queryForObject("SELECT COUNT(*)"+from,Long.class,args.toArray());
        int limit=Math.max(1,Math.min(100,size)), offset=(Math.max(1,Math.min(page,100000))-1)*limit;
        args.add(limit); args.add(offset);
        String sql="SELECT q.*,u.username,h.username handlerName FROM ("+union+") q LEFT JOIN `user` u ON u.user_id=q.senderId LEFT JOIN `user` h ON h.user_id=q.handlerId"+filter+" ORDER BY q.createdAt DESC,q.kind,q.id DESC LIMIT ? OFFSET ?";
        return Map.of("rows",jdbc.queryForList(sql,args.toArray()),"total",total==null?0:total);
    }
    @Override
    public List<Map<String,Object>> events(String kind,long id) {
        Source s=source(kind);
        if(!supervisor()) {
            handler(kind);
            Integer count=jdbc.queryForObject("SELECT COUNT(*) FROM "+s.table()+" WHERE "+s.key()+"=? AND (handled_by=? OR status='open')",Integer.class,id,uid());
            if(count==null || count==0) throw new BusinessException(403,"无权查看处理记录");
        }
        return jdbc.queryForList("SELECT e.action,e.note,e.created_at createdAt,u.username actor FROM work_event e LEFT JOIN `user` u ON u.user_id=e.actor_id WHERE e.kind=? AND e.item_id=? ORDER BY e.id",kind,id);
    }
    @Override
    @Transactional
    public void report(String kind,long id,String content) {
        handler(kind); Source s=source(kind);
        Integer count=jdbc.queryForObject("SELECT COUNT(*) FROM "+s.table()+" WHERE "+s.key()+"=? AND handled_by=?",Integer.class,id,uid());
        if(count==null || count==0) throw new BusinessException(403,"只能汇报自己处理的诉求");
        jdbc.update("INSERT INTO work_report(kind,item_id,librarian_id,content) VALUES(?,?,?,?)",kind,id,uid(),note(content));
        event(kind,id,"report",content.trim());
        notices.sendToRole("super_admin","收到图书管理员汇报","图书管理员提交了诉求处理汇报，请前往诉求工作台查看。");
    }
    @Override
    public Map<String,Object> reports(int page,int size) {
        if(!librarian() && !supervisor()) throw new BusinessException(403,"没有汇报查看权限");
        String sql="SELECT r.id,r.kind,r.item_id itemId,r.content,r.response,r.created_at createdAt,r.responded_at respondedAt,u.username librarian FROM work_report r LEFT JOIN `user` u ON u.user_id=r.librarian_id";
        String filter=supervisor() ? "" : " WHERE r.librarian_id=?";
        java.util.ArrayList<Object> args=new java.util.ArrayList<>();
        if(!supervisor()) args.add(uid());
        Long total=jdbc.queryForObject("SELECT COUNT(*) FROM work_report r"+filter,Long.class,args.toArray());
        int limit=Math.max(1,Math.min(100,size)), offset=(Math.max(1,Math.min(page,100000))-1)*limit;
        args.add(limit); args.add(offset);
        return Map.of("rows",jdbc.queryForList(sql+filter+" ORDER BY r.id DESC LIMIT ? OFFSET ?",args.toArray()),"total",total==null?0:total);
    }
    @Override
    @Transactional
    public void respond(long id,String content) {
        if(!supervisor()) throw new BusinessException(403,"仅超级管理员可回复汇报");
        List<Map<String,Object>> rows=jdbc.queryForList("SELECT librarian_id,kind,item_id FROM work_report WHERE id=? FOR UPDATE",id);
        if(rows.isEmpty()) throw new BusinessException(404,"汇报不存在");
        String text=note(content);
        jdbc.update("UPDATE work_report SET response=?,responded_by=?,responded_at=NOW() WHERE id=?",text,uid(),id);
        event(String.valueOf(rows.get(0).get("kind")),((Number)rows.get(0).get("item_id")).longValue(),"response",text);
        jdbc.update("INSERT INTO user_notice(user_id,type,title,content) VALUES(?,'message','汇报已回复',?)",rows.get(0).get("librarian_id"),text.substring(0,Math.min(1000,text.length())));
    }
}
