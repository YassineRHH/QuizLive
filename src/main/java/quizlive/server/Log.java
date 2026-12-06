package quizlive.server;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Journal du serveur : chaque ligne est préfixée par l'heure et la
 * technologie concernée ([RMI], [JMS], [TCP], [JEU]). Cela permet de
 * suivre dans la console quelle technologie intervient à quel moment.
 */
final class Log {

    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("HH:mm:ss");

    private Log() { }

    static synchronized void info(String techno, String message) {
        System.out.println(LocalTime.now().format(HEURE) + " [" + techno + "] " + message);
    }

    static synchronized void erreur(String techno, String message, Throwable e) {
        System.err.println(LocalTime.now().format(HEURE) + " [" + techno + "] ERREUR : " + message
                + (e != null ? " (" + e.getMessage() + ")" : ""));
    }
}
