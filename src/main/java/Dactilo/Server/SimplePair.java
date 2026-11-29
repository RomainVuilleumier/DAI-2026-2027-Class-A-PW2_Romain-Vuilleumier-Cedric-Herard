package Dactilo.Server;

/**
 * Pair of elements of different types
 *
 * @param <T> first type
 * @param <U> second type
 */
public class SimplePair<T, U> {
    private T first;
    private U second;

    public SimplePair() {
    }

    /**
     * create a pair of elements of different types
     *
     * @param first  first element to be stocked
     * @param second second element to be stocked
     */
    public SimplePair(T first, U second) {
        this.first = first;
        this.second = second;
    }

    /**
     * sets the first element to a new element
     *
     * @param newFirst new element
     */
    public void setFirst(T newFirst) {
        first = newFirst;
    }

    /**
     * sets the second element to a new element
     *
     * @param newSecond new element
     */
    public void setSecond(U newSecond) {
        second = newSecond;
    }

    /**
     * gets the first element
     *
     * @return the first element
     */
    public T getFirst() {
        return first;
    }

    /**
     * gets the second element
     *
     * @return the second element
     */
    public U getSecond() {
        return second;
    }
}
