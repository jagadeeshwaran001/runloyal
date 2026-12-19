package com.runloyal.identity.web;

import com.runloyal.common.exception.ForbiddenTenantException;
import com.runloyal.common.security.TenantContextHolder;
import com.runloyal.common.security.TenantPrincipal;
import com.runloyal.identity.web.dto.InternalPrincipalResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Resolves the principal for a relayed end-user access token. A caller may only resolve the
 * subject of the token it presents, so this endpoint cannot be used to enumerate other users.
 */
@RestController
@RequestMapping("/internal/users")
public class InternalIdentityController {

    @GetMapping("/by-subject/{oktaSubject}")
    public InternalPrincipalResponse resolveBySubject(@PathVariable String oktaSubject) {
        TenantPrincipal principal = TenantContextHolder.require();
        if (!principal.oktaSubject().equals(oktaSubject)) {
            throw new ForbiddenTenantException("Token subject does not match the requested subject");
        }
        return InternalPrincipalResponse.from(principal);
    }
}
