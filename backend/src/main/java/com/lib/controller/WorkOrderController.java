package com.lib.controller;

import com.lib.common.Result;
import com.lib.config.RequireLogin;
import com.lib.service.WorkOrderService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/work-orders")
@RequireLogin
@RequiredArgsConstructor
public class WorkOrderController {
    private final WorkOrderService work;
    @GetMapping public Result<Map<String,Object>> list(@RequestParam(defaultValue="inbox") String scope,
        @RequestParam(defaultValue="1") int page,@RequestParam(defaultValue="20") int size,
        @RequestParam(required=false) String kind) {
        return Result.success(work.list(scope,page,size,kind));
    }
    @GetMapping("/{kind}/{id}/events") public Result<List<Map<String,Object>>> events(@PathVariable String kind,@PathVariable long id) {
        return Result.success(work.events(kind,id));
    }
    @PostMapping("/{kind}/{id}/claim") public Result<Void> claim(@PathVariable String kind,@PathVariable long id) {
        work.claim(kind,id); return Result.success();
    }
    @PostMapping("/{kind}/{id}/progress") public Result<Void> progress(@PathVariable String kind,@PathVariable long id,@RequestBody Map<String,String> body) {
        work.progress(kind,id,body.get("content")); return Result.success();
    }
    @PostMapping("/{kind}/{id}/report") public Result<Void> report(@PathVariable String kind,@PathVariable long id,@RequestBody Map<String,String> body) {
        work.report(kind,id,body.get("content")); return Result.success();
    }
    @GetMapping("/reports") public Result<Map<String,Object>> reports(@RequestParam(defaultValue="1") int page,
        @RequestParam(defaultValue="20") int size) { return Result.success(work.reports(page,size)); }
    @PostMapping("/reports/{id}/response") public Result<Void> respond(@PathVariable long id,@RequestBody Map<String,String> body) {
        work.respond(id,body.get("content")); return Result.success();
    }
}
