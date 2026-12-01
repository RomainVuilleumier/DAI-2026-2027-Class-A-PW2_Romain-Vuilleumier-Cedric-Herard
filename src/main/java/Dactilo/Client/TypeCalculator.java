package Dactilo.Client;

import java.util.ArrayList;
import java.util.Objects;
import java.util.concurrent.Semaphore;

/**
 * Calculation engine tracking typing progress, character accuracy, elapsed time, and WPM.
 */
public class TypeCalculator {

    /**
     * Validation status of a character position relative to the target text.
     */
    public enum CharStatus {
        /** Character position in the target text not yet reached. */
        PENDING,
        /** Typed character matches the target text at the same index. */
        CORRECT,
        /** Typed character differs from the target text or exceeds its length. */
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
     * Initializes the calculator without a predefined target text (waiting for the round to start).
     *
     * @param endgame semaphore released when the target text is completely and accurately typed (may be {@code null})
     */
    public TypeCalculator(Semaphore endgame) {
        this("", endgame);
    }

    /**
     * Initializes the calculator with the target reference text to be typed.
     *
     * @param targetText reference text (must not be {@code null})
     * @param endgame    semaphore released when the target text is completely and accurately typed (may be {@code null})
     */
    public TypeCalculator(String targetText, Semaphore endgame) {
        this.targetText = Objects.requireNonNull(targetText, "targetText must not be null");
        this.statuses = new ArrayList<>(targetText.length());
        this.typedBuffer = new StringBuilder();
        this.end = endgame;
        reset();
    }

    /**
     * Sets a new target text and resets all typing metrics and state.
     *
     * @param targetText new reference text (must not be {@code null})
     */
    public synchronized void setTargetText(String targetText) {
        this.targetText = Objects.requireNonNull(targetText, "targetText must not be null");
        reset();
        this.started = !this.targetText.isEmpty();
    }

    /**
     * Records a character typed at the current cursor position, allows over-typing beyond
     * target length, and stops the timer once the typed string matches the target text.
     *
     * @param typedChar character typed by the user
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
     * Moves the cursor back by one character if possible: removes characters typed past
     * the target length and resets positions within the target text to {@link CharStatus#PENDING}.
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
     * Resets the input buffer, keystroke counters, character statuses, and timer.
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
     * Returns the target reference text to be typed.
     *
     * @return reference text
     */
    public String getTargetText() {
        return targetText;
    }

    /**
     * Returns the string currently typed by the user.
     *
     * @return typed text
     */
    public synchronized String getTypedText() {
        return typedBuffer.toString();
    }

    /**
     * Returns the validation status of a character at a given index.
     *
     * @param index character position
     * @return character status ({@link CharStatus#PENDING}, {@link CharStatus#CORRECT}, or {@link CharStatus#WRONG})
     */
    public synchronized CharStatus getStatusAt(int index) {
        if (index < 0 || index >= statuses.size()) {
            return CharStatus.WRONG;
        }
        return statuses.get(index);
    }

    /**
     * Returns the current cursor index in the typed buffer.
     *
     * @return current character index
     */
    public synchronized int getCurrentIndex() {
        return currentIndex;
    }

    /**
     * Checks whether typing is complete, i.e., the typed text strictly matches the target text.
     *
     * @return {@code true} if the typed text equals the target text, {@code false} otherwise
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
     * Computes completion progress as a percentage of the target text length.
     * Capped at 100% if input exceeds the target length.
     *
     * @return progress percentage (0.0 to 100.0)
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
     * Computes overall typing accuracy as a percentage across all keystrokes made.
     *
     * @return accuracy percentage (0.0 to 100.0)
     */
    public synchronized double getAccuracyPercent() {
        if (totalKeystrokes == 0) {
            return 100.0;
        }
        return (correctKeystrokes * 100.0) / totalKeystrokes;
    }

    /**
     * Returns the elapsed time in seconds since the first keystroke.
     *
     * @return elapsed duration in seconds
     */
    public synchronized double getElapsedSeconds() {
        if (startTimeNanos < 0L) {
            return 0.0;
        }
        long end = isFinished() && endTimeNanos >= startTimeNanos ? endTimeNanos : System.nanoTime();
        return Math.max(0L, end - startTimeNanos) / 1_000_000_000.0;
    }

    /**
     * Computes typing speed in words per minute (WPM), based on the standard 5 characters per word.
     *
     * @return typing speed in WPM
     */
    public synchronized double getWpm() {
        double elapsedMinutes = getElapsedSeconds() / 60.0;
        if (elapsedMinutes <= 0.0 || correctKeystrokes == 0) {
            return 0.0;
        }
        return (correctKeystrokes / 5.0) / elapsedMinutes;
    }
}