package Dactilo.Server;

/**
 * Generic immutable-style holder for a pair of values of potentially different types.
 *
 * @param <T> type of the first element
 * @param <U> type of the second element
 */
public class SimplePair<T, U> {

    private T first;
    private U second;

    /**
     * Creates an empty pair with {@code null} elements.
     */
    public SimplePair() {
    }

    /**
     * Creates a pair initialized with the given elements.
     *
     * @param first  first element stored in the pair
     * @param second second element stored in the pair
     */
    public SimplePair(T first, U second) {
        this.first = first;
        this.second = second;
    }

    /**
     * Updates the first element stored in the pair.
     *
     * @param newFirst replacement value for the first element
     */
    public void setFirst(T newFirst) {
        first = newFirst;
    }

    /**
     * Updates the second element stored in the pair.
     *
     * @param newSecond replacement value for the second element
     */
    public void setSecond(U newSecond) {
        second = newSecond;
    }

    /**
     * Returns the first element of the pair.
     *
     * @return first element
     */
    public T getFirst() {
        return first;
    }

    /**
     * Returns the second element of the pair.
     *
     * @return second element
     */
    public U getSecond() {
        return second;
    }
}