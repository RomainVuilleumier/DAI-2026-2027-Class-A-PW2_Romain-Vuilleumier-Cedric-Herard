package Dactilo.Server;

import java.util.concurrent.atomic.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Class to manage a game lobby
 */
public class GameData {
    static ConcurrentLinkedQueue<GameData> games = new ConcurrentLinkedQueue<>();
    private final AtomicBoolean hasStarted = new AtomicBoolean(false);
    private final AtomicInteger nbClients = new AtomicInteger(0);
    private final int nbSlots;
    private final AtomicIntegerArray clients; //used as a Boolean atomic array because it does not seem to exist
    private final AtomicInteger nextFinisherPlace = new AtomicInteger(1);
    private final CyclicBarrier gate;//used to ensure that all threads gets notified by the start of the game
    static ReentrantLock mutex = new ReentrantLock();
    final String goal;

    /**
     * Create a game lobby
     *
     * @param goal            text to be copied by the clients
     * @param maxNumberClient number of clients the lobby needs to wait
     */
    public GameData(String goal, int maxNumberClient) {
        nbSlots = maxNumberClient;
        gate = new CyclicBarrier(nbSlots);
        clients = new AtomicIntegerArray(new int[maxNumberClient]);
        this.goal = goal;
        games.add(this);
    }

    /**
     * command for a client to leave the game lobby
     *
     * @param clientId id of the client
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
     * resets the game to its original state to allow other clients to come and play another game
     */
    void resetGame() {
        gate.reset();
        hasStarted.set(false);
        nextFinisherPlace.set(1);
        games.add(this);
    }

    /**
     * Function to add a client in the game
     *
     * @return the id of the newly added client
     * @throws Exception in case the client is joining an already full game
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
     * reserves a slot in the game
     *
     * @return the selected slot
     * @throws Exception in case the game is somehow already full when trying to access this part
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
     * Finds and join a game
     *
     * @return a SimplePair<Integer,GameData> where the Integer accessible by .getFirst() is the id of the client and the GameData accessible by .getSecond() is the game he joined
     * @throws Exception in case of a badly made logic that lets user join full game (should not happen)
     */
    static protected SimplePair<Integer, GameData> findAndJoinGame() throws Exception {
        GameData result;
        mutex.lock(); //ensures that only one client tries to join a game at the exact same instant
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
     * Gives the position of the client that calls this, considers that it happens only once by client and that he finished at this point
     *
     * @return his position
     */
    protected int getPosition() {
        return nextFinisherPlace.getAndIncrement();
    }

    /**
     * used to know if a game has started or not
     *
     * @return true if it has started, false if not
     */
    protected boolean Started() {
        return hasStarted.get();
    }

    public void startGame(){
        hasStarted.set(true);
    }

    /**
     * wait for the game to start, watch out, your connection will still be received if you leave while waiting and will not free your slot
     * @throws BrokenBarrierException uses a barrier that can unexpectedly break depending on the OS
     * @throws InterruptedException If interrupted, throw an exception
     */
    void waitStart() throws BrokenBarrierException, InterruptedException {
        gate.await();
    }

    static public void resetQueue(){
        games.clear();
    }
}
