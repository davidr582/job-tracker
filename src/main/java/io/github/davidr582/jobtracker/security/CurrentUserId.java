package io.github.davidr582.jobtracker.security;

import io.swagger.v3.oas.annotations.Parameter;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

/**
 * Liefert die ID des angemeldeten Nutzers als Controller-Parameter:
 *
 * <pre>
 * &#64;GetMapping
 * public List&lt;...&gt; findAll(&#64;CurrentUserId Long userId) { ... }
 * </pre>
 *
 * <p>Wie es funktioniert: Nach erfolgreicher Prüfung des Tokens ist das {@code Jwt}
 * der "Principal" (wer ist angemeldet). {@link AuthenticationPrincipal} holt ihn
 * in den Controller, und die SpEL-Expression liest daraus den Claim "sub"
 * (die Nutzer-ID) als Long. Diese Annotation fasst das zu einem kurzen Namen
 * zusammen (eine "Meta-Annotation").
 *
 * <p>{@code @Parameter(hidden = true)}: In Swagger soll das nicht als Eingabefeld
 * erscheinen, es kommt ja aus dem Token.
 */
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@AuthenticationPrincipal(expression = "T(java.lang.Long).valueOf(subject)")
@Parameter(hidden = true)
public @interface CurrentUserId {
}
