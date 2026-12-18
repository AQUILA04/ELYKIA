package com.optimize.common.securities.config;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marque une tâche {@code @Scheduled} qui doit volontairement s'exécuter sur chaque instance,
 * sans {@code @SchedulerLock} : elle ne modifie que l'état local de l'instance
 * (jauges Prometheus, caches) et jamais la base ni un service externe.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface RunOnEveryInstance {
}
