package com.lib.controller;

import com.lib.common.LoginUser;
import com.lib.common.Result;
import com.lib.config.RequireLogin;
import com.lib.service.EngagementService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/engagement")
@RequireLogin
@RequiredArgsConstructor
public class EngagementController {
    private final EngagementService service;

    @GetMapping("/notices")
    public Result<List<Map<String, Object>>> notices() { return Result.success(service.notices()); }

    @PostMapping("/notices/{id}/read")
    public Result<Void> read(@PathVariable long id) { service.readNotice(id); return Result.success(); }

    @PostMapping("/notices/read-all")
    public Result<Void> readAll() { service.readAllNotices(); return Result.success(); }

    @GetMapping("/messages")
    public Result<List<Map<String, Object>>> messages(@RequestParam(required = false) String category,
                                                       @RequestParam(required = false) String status) {
        return Result.success(service.messages(category, status));
    }

    @PostMapping("/messages")
    public Result<Void> sendMessage(@RequestBody Map<String, String> body) { service.sendMessage(body); return Result.success(); }

    @PostMapping("/messages/{id}/reply")
    public Result<Void> reply(@PathVariable long id, @RequestBody Map<String, String> body) { service.reply(id, body.get("reply")); return Result.success(); }

    @GetMapping("/announcements")
    public Result<List<Map<String, Object>>> announcements() { return Result.success(service.announcements()); }

    @PostMapping("/announcements")
    public Result<Void> publish(@RequestBody Map<String, String> body) { service.publish(body); return Result.success(); }

    @GetMapping("/reputation")
    public Result<Map<String, Object>> reputation() { return Result.success(service.reputation()); }
}
