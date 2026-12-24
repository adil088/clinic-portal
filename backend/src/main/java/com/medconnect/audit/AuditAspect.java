package com.medconnect.audit;

import com.medconnect.common.security.CurrentUser;
import com.medconnect.common.tenant.TenantContext;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.annotation.Order;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Ordered outside the transaction advice, so only committed changes are logged. */
@Aspect
@Component
@Order(100)
@RequiredArgsConstructor
public class AuditAspect {
    private final AuditLogService auditLog;
    private final SpelExpressionParser parser = new SpelExpressionParser();
    private final DefaultParameterNameDiscoverer names = new DefaultParameterNameDiscoverer();

    @AfterReturning(pointcut = "@annotation(audited)", returning = "result")
    public void record(JoinPoint call, Audited audited, Object result) {
        auditLog.record(TenantContext.clinicId().orElse(null), CurrentUser.optionalId().orElse(null),
                audited.action(), audited.entity(), entityId(call, audited, result), clientIp());
    }

    private String entityId(JoinPoint call, Audited audited, Object result) {
        if (audited.id().isEmpty()) return null;
        var method = ((MethodSignature) call.getSignature()).getMethod();
        var context = new MethodBasedEvaluationContext(call.getTarget(), method, call.getArgs(), names);
        context.setVariable("result", result);
        return parser.parseExpression(audited.id()).getValue(context, String.class);
    }

    private static String clientIp() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
                ? attributes.getRequest().getRemoteAddr() : null;
    }
}
