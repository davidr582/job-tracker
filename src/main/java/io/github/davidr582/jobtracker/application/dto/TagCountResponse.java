package io.github.davidr582.jobtracker.application.dto;

/** Ein Tag und wie viele eigene Bewerbungen es tragen. */
public record TagCountResponse(String name, long count) {
}
