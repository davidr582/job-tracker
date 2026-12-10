/*
 * Zeichnet die Diagramme der Statistikseite mit Chart.js.
 *
 * Jedes <canvas class="chart"> bringt seine Daten selbst mit:
 *   data-kind  = "columns" (Säulen), "bars" (liegende Balken) oder "grouped" (liegende Balken,
 *                mehrere Reihen pro Beschriftung)
 *   data-chart = JSON {labels: [...], series: [{label, values: [...]}]}
 *
 * Farben, Schrift und Linien kommen aus CSS-Variablen (app.css), damit hell/dunkel stimmt.
 */
(function () {
    'use strict';

    if (typeof Chart === 'undefined') {
        return;   // Chart.js nicht geladen: Die Tabellen zeigen die Zahlen trotzdem
    }

    var css = getComputedStyle(document.documentElement);
    function cssVar(name) {
        return css.getPropertyValue(name).trim();
    }

    // Feste Reihenfolge, nie durchwechseln: Reihe 1 ist immer Farbe 1 usw.
    var seriesColors = [cssVar('--chart-1'), cssVar('--chart-2'), cssVar('--chart-3'), cssVar('--chart-4')];
    var reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

    Chart.defaults.font.family = getComputedStyle(document.body).fontFamily;
    Chart.defaults.color = cssVar('--chart-ink');
    Chart.defaults.borderColor = cssVar('--chart-grid');

    function valueAxis() {
        return {
            beginAtZero: true,
            ticks: { precision: 0 },              // nur ganze Zahlen: "1,5 Bewerbungen" gibt es nicht
            grid: { color: cssVar('--chart-grid') },
            border: { display: false }
        };
    }

    function categoryAxis() {
        return {
            grid: { display: false },
            border: { color: cssVar('--chart-axis') }
        };
    }

    function draw(canvas) {
        var data = JSON.parse(canvas.dataset.chart);
        var kind = canvas.dataset.kind;
        var horizontal = kind === 'bars' || kind === 'grouped';
        var multi = data.series.length > 1;

        if (kind === 'grouped') {
            // Höhe passend zur Zahl der Gruppen: Bei nur einer Quelle stünden die Balken
            // sonst verloren in einer großen Fläche.
            canvas.parentElement.style.height = (4 + data.labels.length * 4.5) + 'rem';
        }

        var datasets = data.series.map(function (s, i) {
            return {
                label: s.label,
                data: s.values,
                backgroundColor: seriesColors[i],
                maxBarThickness: 24,              // schmale Balken, der Rest bleibt Luft
                borderRadius: 4,
                borderSkipped: 'start',           // abgerundet nur am Ende, gerade an der Grundlinie
                categoryPercentage: multi ? 0.8 : 0.9,
                barPercentage: multi ? 0.92 : 0.9 // kleine Lücke zwischen den Säulen einer Gruppe
            };
        });

        new Chart(canvas, {
            type: 'bar',
            data: { labels: data.labels, datasets: datasets },
            options: {
                indexAxis: horizontal ? 'y' : 'x',
                locale: 'de-DE',
                responsive: true,
                maintainAspectRatio: false,       // Höhe kommt aus .chart-box
                animation: reduceMotion ? false : { duration: 400 },
                interaction: { mode: 'index', intersect: false },   // Tooltip schon in der Nähe der Säule
                scales: horizontal
                    ? { x: valueAxis(), y: categoryAxis() }
                    : { x: categoryAxis(), y: valueAxis() },
                plugins: {
                    legend: {                     // eine Reihe braucht keine Legende, mehrere schon
                        display: multi,
                        position: 'top',
                        align: 'start',
                        labels: { boxWidth: 12, boxHeight: 12, useBorderRadius: true, borderRadius: 2 }
                    },
                    tooltip: { boxPadding: 4 }
                }
            }
        });
    }

    document.querySelectorAll('canvas.chart[data-chart]').forEach(draw);
})();
