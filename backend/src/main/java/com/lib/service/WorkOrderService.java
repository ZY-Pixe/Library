package com.lib.service;

import java.util.List;
import java.util.Map;

public interface WorkOrderService {
    void claim(String kind, long id);

    void progress(String kind, long id, String content);

    void finished(String kind, long id, String content);

    Map<String, Object> list(String scope, int page, int size, String kind);

    List<Map<String, Object>> events(String kind, long id);

    void report(String kind, long id, String content);

    Map<String, Object> reports(int page, int size);

    void respond(long id, String content);
}
