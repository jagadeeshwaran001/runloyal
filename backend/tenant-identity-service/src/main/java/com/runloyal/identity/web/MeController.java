package com.runloyal.identity.web;

import com.runloyal.common.security.TenantContextHolder;
import com.runloyal.identity.web.dto.MeResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class MeController {

    @GetMapping("/me")
    public MeResponse me() {
        return MeResponse.from(TenantContextHolder.require());
    }
}
