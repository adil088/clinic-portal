package com.medconnect.audit;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Logs a successful call to audit_log. */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Audited {
    AuditAction action();

    String entity();

    /** SpEL for the entity id, over the method's parameters and #result. */
    String id() default "";
}
