package io.github.davidr582.jobtracker.suggestion;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Vergleicht Firmennamen "unscharf". In der Mail steht "Nordlicht Software", in der App
 * "Nordlicht Software GmbH": Das soll trotzdem als dieselbe Firma erkannt werden.
 *
 * <p>Vorgehen: beide Namen vereinfachen (klein, ohne Akzente und Satzzeichen, ohne
 * Rechtsformen wie GmbH oder AG) und dann vergleichen. Gleich ergibt 2 Punkte, "der eine
 * steckt im anderen" 1 Punkt, sonst 0.
 */
final class CompanyNameMatcher {

    /** Wörter, die nichts über die Firma selbst aussagen. */
    private static final Set<String> NOISE = Set.of(
            "gmbh", "mbh", "ag", "se", "kg", "kgaa", "co", "ug", "ohg", "gbr", "ev", "haftungsbeschrankt",
            "inc", "ltd", "llc", "plc", "corp", "corporation", "company", "group", "gruppe", "holding",
            "the", "und", "and");

    /** Kürzer als 3 Zeichen ("ab", "it") wäre "steckt drin" zu oft zufällig wahr. */
    private static final int MIN_CONTAINED_LENGTH = 3;

    private CompanyNameMatcher() {
    }

    static int score(String a, String b) {
        String left = normalize(a);
        String right = normalize(b);
        if (left.isEmpty() || right.isEmpty()) {
            return 0;
        }
        if (left.equals(right)) {
            return 2;
        }
        boolean leftIsShorter = left.length() <= right.length();
        String shorter = leftIsShorter ? left : right;
        String longer = leftIsShorter ? right : left;
        // Nur ganze Wörter: "bergwerk" steckt in "bergwerk digital", aber "werk" nicht
        return shorter.length() >= MIN_CONTAINED_LENGTH && (" " + longer + " ").contains(" " + shorter + " ") ? 1 : 0;
    }

    /** "Bergwerk Digital AG" → "bergwerk digital", "Müller & Söhne GmbH" → "muller sohne". */
    static String normalize(String name) {
        if (name == null) {
            return "";
        }
        // Zerlegt "ü" in "u" + Umlautpunkte; die Punkte fallen dann mit den Satzzeichen weg
        String plain = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return Arrays.stream(plain.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+"))
                .filter(word -> !word.isEmpty() && !NOISE.contains(word))
                .collect(Collectors.joining(" "));
    }
}
