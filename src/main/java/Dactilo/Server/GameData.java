package Dactilo.Server;

import java.util.concurrent.atomic.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Thread-safe representation and queue manager for a multiplayer typing game lobby.
 * Coordinates slot allocation, synchronized round start via a {@link CyclicBarrier},
 * finisher placement assignment, and lobby resets.
 */
public class GameData {

    /** Queue of lobbies currently accepting players. */
    static ConcurrentLinkedQueue<GameData> games = new ConcurrentLinkedQueue<>();

    private final AtomicBoolean hasStarted = new AtomicBoolean(false);
    private final AtomicInteger nbClients = new AtomicInteger(0);
    private final int nbSlots;
    private final AtomicIntegerArray clients;
    private final AtomicInteger nextFinisherPlace = new AtomicInteger(1);
    private final CyclicBarrier gate;

    /** Lock serializing lobby queue operations and slot state transitions. */
    static ReentrantLock mutex = new ReentrantLock();

    /** Target text that players in this lobby must type. */
    final String goal;

    /**
     * Creates a new game lobby with the given target text and capacity,
     * and registers it in the available lobbies queue.
     *
     * @param goal            target text to be copied by clients
     * @param maxNumberClient maximum number of players required to fill and start the lobby
     */
    public GameData(String goal, int maxNumberClient) {
        nbSlots = maxNumberClient;
        gate = new CyclicBarrier(nbSlots);
        clients = new AtomicIntegerArray(new int[maxNumberClient]);
        this.goal = goal;
        games.add(this);
    }

    /**
     * Removes a client from a lobby slot, decrementing active player count and resetting
     * the lobby when the last active player leaves an already started round.
     *
     * @param clientId slot index of the client leaving the lobby
     */
    void leaveGame(int clientId) {
        mutex.lock();
        if (clientId < 0 || clientId >= nbSlots) {
            return;
        }

        if (clients.get(clientId) == 0) {
            return;
        }

        System.out.println("[Server Game] the client " + clientId + " leaves the game");
        clients.set(clientId, 0);

        int remainingClients = nbClients.decrementAndGet();

        if (hasStarted.get() && remainingClients == 0) {
            resetGame();
        }
        mutex.unlock();
    }

    /**
     * Resets the lobby barrier, start flag, and finisher counter so it can host another round.
     */
    void resetGame() {
        gate.reset();
        hasStarted.set(false);
        nextFinisherPlace.set(1);
        games.add(this);
    }

    /**
     * Reserves a slot for a joining client and marks the lobby as started once full.
     *
     * @return assigned slot index for the client
     * @throws Exception if no free slot is available when attempting to join
     */
    private int clientComes() throws Exception {
        mutex.lock();
        int index = reserveFreeSlot();
        System.out.println("[Server Game] the client " + index + " joined the game");

        int count = nbClients.incrementAndGet();

        if (count == nbSlots && !hasStarted.get()) {
            games.remove(this);
            hasStarted.set(true);
        }
        mutex.unlock();
        return index;
    }

    /**
     * Finds and atomically claims the first unoccupied player slot in this lobby.
     *
     * @return index of the reserved slot
     * @throws Exception if all slots are already occupied
     */
    private int reserveFreeSlot() throws Exception {
        for (int i = 0; i < nbSlots; i++) {
            if (clients.compareAndSet(i, 0, 1)) {
                return i;
            }
        }
        throw new Exception("Trying to join a complete game");
    }

    /**
     * Finds the first available lobby in the queue and enrolls a client into it.
     *
     * @return a {@link SimplePair} containing the assigned client slot ID and the joined {@link GameData},
     *         or {@code null} if no lobby is available
     * @throws Exception if slot reservation fails on a full lobby
     */
    static protected SimplePair<Integer, GameData> findAndJoinGame() throws Exception {
        GameData result;
        mutex.lock();
        result = games.peek();
        if (result == null) {
            mutex.unlock();
            return null;
        }
        int index = result.clientComes();
        mutex.unlock();
        return new SimplePair<>(index, result);
    }

    /**
     * Returns the next finishing rank ({@code 1}-based) for a player who completed the text.
     *
     * @return assigned placement position
     */
    protected int getPosition() {
        return nextFinisherPlace.getAndIncrement();
    }

    /**
     * Indicates whether this lobby's round has started.
     *
     * @return {@code true} if the game has started, {@code false} otherwise
     */
    protected boolean Started() {
        return hasStarted.get();
    }

    /**
     * Marks this lobby's game as started.
     */
    public void startGame() {
        hasStarted.set(true);
    }

    /**
     * Waits on the lobby's {@link CyclicBarrier} until all required players have joined.
     *
     * @throws BrokenBarrierException if the barrier is broken or reset while waiting
     * @throws InterruptedException   if the waiting thread is interrupted
     */
    void waitStart() throws BrokenBarrierException, InterruptedException {
        gate.await();
    }

    /**
     * Clears all lobbies from the available games queue.
     */
    static public void resetQueue() {
        games.clear();
    }
}