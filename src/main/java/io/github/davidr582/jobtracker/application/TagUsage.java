package io.github.davidr582.jobtracker.application;

/**
 * Eine "Interface-Projektion" von Spring Data: Die Abfrage liefert keine Entities,
 * sondern nur die Spalten, die hier als Getter stehen. Spring Data erzeugt zur
 * Laufzeit eine Klasse, die das Interface umsetzt, und ordnet die Spalten über
 * ihre Aliase zu ({@code ... as name, count(a) as count}).
 *
 * <p>Vorteil: Es werden nur zwei Werte pro Zeile übertragen, keine kompletten
 * Bewerbungen, und Hibernate muss nichts davon im Speicher verwalten.
 */
public interface TagUsage {

    String getName();

    long getCount();
}
