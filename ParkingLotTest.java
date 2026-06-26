package com.parking;

import com.parking.exception.InvalidTicketException;
import com.parking.exception.ParkingLotFullException;
import com.parking.model.*;
import com.parking.service.*;
import com.parking.strategy.HourlyFeeStrategy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Lightweight test harness (no JUnit dependency — runs standalone).
 * Each test method asserts a condition; failures throw AssertionError.
 */
public class ParkingLotTest {

    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) throws Exception {
        new ParkingLotTest().runAll();
        System.out.printf("%n=== Tests: %d passed, %d failed ===%n", passed, failed);
        if (failed > 0) System.exit(1);
    }

    void runAll() throws Exception {
        test("checkIn assigns nearest floor spot",        this::testNearestFloor);
        test("checkOut releases spot and charges fee",    this::testCheckOut);
        test("double check-in same plate throws",         this::testDoubleCheckIn);
        test("lot full throws ParkingLotFullException",   this::testLotFull);
        test("invalid ticket throws",                     this::testInvalidTicket);
        test("fee min 1 hour for 0 min stay",             this::testFeeMinimum);
        test("fee rounds up partial hour",                this::testFeePartialHour);
        test("concurrent check-in no spot double-claim",  this::testConcurrency);
    }

    // ── Individual tests ──────────────────────────────────────────────────────

    void testNearestFloor() {
        ParkingLot lot = buildLot(3, 2, 0, 0);
        Ticket t = lot.checkIn(new Vehicle("TEST01", VehicleType.MOTORCYCLE));
        assertEquals(1, t.getSpot().getFloor(), "should assign floor 1 first");
    }

    void testCheckOut() {
        ParkingLot lot = buildLot(1, 0, 2, 0);
        Ticket t = lot.checkIn(new Vehicle("CAR01", VehicleType.CAR));
        assertFalse(t.getSpot().isAvailable(), "spot must be occupied after check-in");

        Ticket closed = lot.checkOut(t.getTicketId());
        assertTrue(closed.isClosed(), "ticket must be closed");
        assertTrue(closed.getFee() > 0, "fee must be positive");
        assertTrue(t.getSpot().isAvailable(), "spot must be free after check-out");
    }

    void testDoubleCheckIn() {
        ParkingLot lot = buildLot(1, 0, 2, 0);
        lot.checkIn(new Vehicle("DUP01", VehicleType.CAR));
        assertThrows(IllegalStateException.class,
            () -> lot.checkIn(new Vehicle("DUP01", VehicleType.CAR)),
            "second check-in of same plate must throw");
    }

    void testLotFull() {
        ParkingLot lot = buildLot(1, 0, 1, 0);
        lot.checkIn(new Vehicle("FULL01", VehicleType.CAR));
        assertThrows(ParkingLotFullException.class,
            () -> lot.checkIn(new Vehicle("FULL02", VehicleType.CAR)),
            "check-in when full must throw");
    }

    void testInvalidTicket() {
        ParkingLot lot = buildLot(1, 0, 1, 0);
        assertThrows(InvalidTicketException.class,
            () -> lot.checkOut("NONEXISTENT"),
            "unknown ticket must throw");
    }

    void testFeeMinimum() {
        HourlyFeeStrategy s = new HourlyFeeStrategy();
        assertEquals(50.0, s.calculate(0, VehicleType.CAR), "0 minutes → 1 hour minimum");
    }

    void testFeePartialHour() {
        HourlyFeeStrategy s = new HourlyFeeStrategy();
        assertEquals(100.0, s.calculate(61, VehicleType.CAR), "61 min → ceil to 2 hours");
    }

    void testConcurrency() throws InterruptedException {
        // 15 threads competing for 10 spots
        ParkingLot lot = buildLot(1, 0, 10, 0);
        int threads = 15;
        ExecutorService ex = Executors.newFixedThreadPool(threads);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        List<String> tickets = new CopyOnWriteArrayList<>();

        for (int i = 0; i < threads; i++) {
            final int idx = i;
            ex.submit(() -> {
                try {
                    Ticket t = lot.checkIn(new Vehicle("CC" + idx, VehicleType.CAR));
                    tickets.add(t.getTicketId());
                    success.incrementAndGet();
                } catch (ParkingLotFullException e) {
                    rejected.incrementAndGet();
                }
            });
        }
        ex.shutdown();
        ex.awaitTermination(5, TimeUnit.SECONDS);

        assertEquals(10, success.get(), "exactly 10 should succeed");
        assertEquals(5,  rejected.get(), "exactly 5 should be rejected");

        // Verify no spot was double-claimed
        long occupiedCount = lot.getAvailability()
                .values().stream()
                .mapToLong(Long::longValue)
                .sum();
        assertEquals(0, (int) occupiedCount, "all 10 spots must be occupied");
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    ParkingLot buildLot(int floors, int small, int medium, int large) {
        return new ParkingLotBuilder("TestLot")
                .floors(floors)
                .slotsPerFloor(SpotType.SMALL,  small)
                .slotsPerFloor(SpotType.MEDIUM, medium)
                .slotsPerFloor(SpotType.LARGE,  large)
                .build();
    }

    void assertEquals(double expected, double actual, String msg) {
        if (Math.abs(expected - actual) > 0.001)
            throw new AssertionError(msg + ": expected " + expected + " got " + actual);
    }

    void assertEquals(int expected, int actual, String msg) {
        if (expected != actual)
            throw new AssertionError(msg + ": expected " + expected + " got " + actual);
    }

    void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    void assertFalse(boolean cond, String msg) {
        if (cond) throw new AssertionError(msg);
    }

    void assertThrows(Class<? extends Exception> type, Runnable action, String msg) {
        try {
            action.run();
            throw new AssertionError(msg + ": expected " + type.getSimpleName() + " but nothing thrown");
        } catch (Exception e) {
            if (!type.isInstance(e))
                throw new AssertionError(msg + ": expected " + type.getSimpleName()
                        + " but got " + e.getClass().getSimpleName());
        }
    }

    void test(String name, ThrowingRunnable action) {
        try {
            action.run();
            System.out.println("  [PASS] " + name);
            passed++;
        } catch (Throwable t) {
            System.out.println("  [FAIL] " + name + " → " + t.getMessage());
            failed++;
        }
    }

    @FunctionalInterface
    interface ThrowingRunnable { void run() throws Exception; }
}
