package com.lib.controller;

import com.lib.common.Result;
import com.lib.config.RequireLogin;
import com.lib.service.OperationsService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/operations")
@RequireLogin
@RequiredArgsConstructor
public class OperationsController {
    private final OperationsService service;
    @GetMapping("/rules")
    public Result<Map<String,Object>> rules() { return Result.success(service.rules()); }
    @GetMapping("/{resource}")
    public Result<List<Map<String,Object>>> list(@PathVariable String resource) { return Result.success(service.list(resource)); }
    @PostMapping("/{action}")
    public Result<Map<String,Object>> act(@PathVariable String action, @RequestBody Map<String,Object> body) {
        return Result.success(service.act(action,body));
    }
}
