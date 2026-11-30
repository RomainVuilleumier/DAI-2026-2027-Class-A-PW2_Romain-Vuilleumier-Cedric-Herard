package Dactilo.Client;

import java.util.ArrayList;
import java.util.Objects;
import java.util.concurrent.Semaphore;

/**
 * Moteur de calcul pour le suivi de frappe, la progression, la précision et les WPM.
 */
public class TypeCalculator {

    /**
     * État de validation d'un caractère saisi ou du texte cible.
     */
    public enum CharStatus {
        /** Caractère du texte cible pas encore atteint. */
        PENDING,
        /** Caractère correspondant au texte cible à la même position. */
        CORRECT,
        /** Caractère différent du texte cible ou en dépassement. */
        WRONG
    }

    private volatile String targetText;
    private final ArrayList<CharStatus> statuses;
    private final StringBuilder typedBuffer;
    private final Semaphore end;

    private boolean started = false;
    private long startTimeNanos = -1L;
    private long endTimeNanos = -1L;

    private int totalKeystrokes = 0;
    private int correctKeystrokes = 0;
    private int currentIndex = 0;

    /**
     * Initialise le calculateur sans texte cible prédéfini (en attente du démarrage de la manche).
     *
     * @param endgame sémaphore libéré lorsque le texte est entièrement saisi (peut être {@code null})
     */
    public TypeCalculator(Semaphore endgame) {
        this("", endgame);
    }

    /**
     * Initialise le calculateur avec le texte cible à saisir.
     *
     * @param targetText texte de référence (non nul)
     * @param endgame    sémaphore libéré lorsque le texte est entièrement saisi (peut être {@code null})
     */
    public TypeCalculator(String targetText, Semaphore endgame) {
        this.targetText = Objects.requireNonNull(targetText, "targetText must not be null");
        this.statuses = new ArrayList<>(targetText.length());
        this.typedBuffer = new StringBuilder();
        this.end = endgame;
        reset();
    }

    /**
     * Définit un nouveau texte cible et réinitialise les statistiques de frappe.
     *
     * @param targetText nouveau texte de référence (non nul)
     */
    public synchronized void setTargetText(String targetText) {
        this.targetText = Objects.requireNonNull(targetText, "targetText must not be null");
        reset();
        this.started = !this.targetText.isEmpty();
    }

    /**
     * Enregistre la saisie d'un caractère à la position courante, autorise le dépassement
     * de longueur et met à jour le chronomètre si le texte est identique à la référence.
     *
     * @param typedChar caractère saisi par l'utilisateur
     */
    public synchronized void onCharTyped(char typedChar) {
        if (isFinished() || targetText.isEmpty() || !started) {
            return;
        }

        if (startTimeNanos < 0L) {
            startTimeNanos = System.nanoTime();
        }

        totalKeystrokes++;
        typedBuffer.append(typedChar);

        boolean isCorrect = currentIndex < targetText.length()
                && typedChar == targetText.charAt(currentIndex);

        CharStatus newStatus = isCorrect ? CharStatus.CORRECT : CharStatus.WRONG;
        if (isCorrect) {
            correctKeystrokes++;
        }

        if (currentIndex < statuses.size()) {
            statuses.set(currentIndex, newStatus);
        } else {
            statuses.add(newStatus);
        }

        currentIndex++;

        if (isFinished()) {
            endTimeNanos = System.nanoTime();
            if (end != null) {
                end.release();
            }
        }
    }

    /**
     * Recule d'un caractère si possible : retire les caractères ajoutés au-delà du texte cible
     * et repasse les positions du texte cible en {@link CharStatus#PENDING}.
     */
    public synchronized void onBackspace() {
        if (currentIndex <= 0 || typedBuffer.isEmpty()) {
            return;
        }
        currentIndex--;
        typedBuffer.deleteCharAt(typedBuffer.length() - 1);

        if (currentIndex < targetText.length()) {
            statuses.set(currentIndex, CharStatus.PENDING);
        } else if (currentIndex < statuses.size()) {
            statuses.remove(currentIndex);
        }
    }

    /**
     * Réinitialise l'état de la saisie, les compteurs et le chronomètre.
     */
    public synchronized void reset() {
        this.started = false;
        this.startTimeNanos = -1L;
        this.endTimeNanos = -1L;
        this.totalKeystrokes = 0;
        this.correctKeystrokes = 0;
        this.currentIndex = 0;
        this.typedBuffer.setLength(0);
        this.statuses.clear();
        for (int i = 0; i < targetText.length(); i++) {
            this.statuses.add(CharStatus.PENDING);
        }
    }

    /**
     * Retourne le texte cible à taper.
     *
     * @return texte de référence
     */
    public String getTargetText() {
        return targetText;
    }

    /**
     * Retourne le texte actuellement écrit.
     *
     * @return chaîne saisie
     */
    public synchronized String getTypedText() {
        return typedBuffer.toString();
    }

    /**
     * Retourne l'état d'un caractère donné.
     *
     * @param index indice du caractère
     * @return statut du caractère ({@link CharStatus#PENDING}, {@link CharStatus#CORRECT} ou {@link CharStatus#WRONG})
     */
    public synchronized CharStatus getStatusAt(int index) {
        if (index < 0 || index >= statuses.size()) {
            return CharStatus.WRONG;
        }
        return statuses.get(index);
    }

    /**
     * Retourne l'indice courant de frappe.
     *
     * @return position courante
     */
    public synchronized int getCurrentIndex() {
        return currentIndex;
    }

    /**
     * Indique si la saisie est terminée, c'est-à-dire si le texte écrit est strictement
     * identique au texte de référence.
     *
     * @return {@code true} si le texte écrit correspond exactement au texte cible, {@code false} sinon
     */
    public synchronized boolean isFinished() {
        if (!started || targetText.isEmpty()) {
            return false;
        }
        if (typedBuffer.length() == targetText.length()
                && typedBuffer.toString().equals(targetText)) {
            if (end != null) {
                end.release();
            }
            return true;
        }
        return false;
    }

    /**
     * Calcule le pourcentage de progression par rapport à la longueur du texte cible.
     * Si la saisie dépasse la longueur du texte cible, la progression est plafonnée à 100 %.
     *
     * @return progression en pourcentage (0.0 à 100.0)
     */
    public synchronized double getProgressPercent() {
        if (targetText.isEmpty()) {
            return 0.0;
        }
        int matchedPrefix = 0;
        int limit = Math.min(typedBuffer.length(), targetText.length());
        for (int i = 0; i < limit; i++) {
            if (typedBuffer.charAt(i) == targetText.charAt(i)) {
                matchedPrefix++;
            } else {
                break;
            }
        }
        return Math.min(100.0, (matchedPrefix * 100.0) / targetText.length());
    }

    /**
     * Calcule la précision globale en pourcentage sur l'ensemble des frappes effectuées.
     *
     * @return précision en pourcentage (0.0 à 100.0)
     */
    public synchronized double getAccuracyPercent() {
        if (totalKeystrokes == 0) {
            return 100.0;
        }
        return (correctKeystrokes * 100.0) / totalKeystrokes;
    }

    /**
     * Retourne le temps écoulé en secondes depuis la première frappe.
     *
     * @return durée écoulée en secondes
     */
    public synchronized double getElapsedSeconds() {
        if (startTimeNanos < 0L) {
            return 0.0;
        }
        long end = isFinished() && endTimeNanos >= startTimeNanos ? endTimeNanos : System.nanoTime();
        return Math.max(0L, end - startTimeNanos) / 1_000_000_000.0;
    }

    /**
     * Calcule la vitesse en mots par minute (WPM), sur la base standard de 5 caractères par mot.
     *
     * @return vitesse en WPM
     */
    public synchronized double getWpm() {
        double elapsedMinutes = getElapsedSeconds() / 60.0;
        if (elapsedMinutes <= 0.0 || correctKeystrokes == 0) {
            return 0.0;
        }
        return (correctKeystrokes / 5.0) / elapsedMinutes;
    }
}