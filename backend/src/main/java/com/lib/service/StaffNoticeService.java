package com.lib.service;

public interface StaffNoticeService {
    void send(String title, String content);

    void sendToRole(String role, String title, String content);
}
