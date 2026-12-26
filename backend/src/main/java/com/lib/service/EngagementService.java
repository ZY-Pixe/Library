package com.lib.service;

import java.util.List;
import java.util.Map;

public interface EngagementService {
    List<Map<String, Object>> notices();
    void readNotice(long id);
    void readAllNotices();
    List<Map<String, Object>> messages(String category, String status);
    void sendMessage(Map<String, String> body);
    void reply(long id, String reply);
    List<Map<String, Object>> announcements();
    void publish(Map<String, String> body);
    Map<String, Object> reputation();
    void assertNotBlacklisted(long userId);
    void processCheckInDeadlines();
}
