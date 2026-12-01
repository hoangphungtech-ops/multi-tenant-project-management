package com.project.backendapi.tenant;

import com.project.backendapi.security.CurrentUser;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/me")
public class MeController {
    private final TenantMembershipService memberships;
    private final CurrentUser currentUser;

    public MeController(TenantMembershipService memberships, CurrentUser currentUser) {
        this.memberships = memberships;
        this.currentUser = currentUser;
    }

    @GetMapping
    public Map<String, Object> me() {
        String userKey = currentUser.userKey(SecurityContextHolder.getContext().getAuthentication());
        return memberships.getMe(userKey);
    }
}
