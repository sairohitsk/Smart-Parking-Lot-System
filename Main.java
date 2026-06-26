package com.parking;

import com.parking.model.*;
import com.parking.service.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

public class Main {

    public static void main(String[] args) throws InterruptedException {
        System.out.println("=== Smart Parking Lot System ===\n");

        // ── Build the lot ─────────────────────────────────────────────────────
        ParkingLot lot = new ParkingLotBuilder("Metro Mall Parking")
                .floors(3)
                .slotsPerFloor(SpotType.SMALL,   5)   // 15 motorcycle spots
                .slotsPerFloor(SpotType.MEDIUM,  10)  // 30 car spots
                .slotsPerFloor(SpotType.LARGE,    2)  //  6 bus spots
                .build();

        System.out.println("Lot created: " + lot.getName());
        printAvailability(lot);

        // ── Simple sequential demo ────────────────────────────────────────────
        System.out.println("\n--- Sequential check-in / check-out ---");

        Vehicle car1  = new Vehicle("MH12AB1234", VehicleType.CAR);
        Vehicle moto1 = new Vehicle("KA01XY9999", VehicleType.MOTORCYCLE);
        Vehicle bus1  = new Vehicle("DL09BUS001", VehicleType.BUS);

        Ticket t1 = lot.checkIn(car1);
        Ticket t2 = lot.checkIn(moto1);
        Ticket t3 = lot.checkIn(bus1);

        printAvailability(lot);

        // Simulate brief parking duration
        Thread.sleep(100);

        lot.checkOut(t1.getTicketId());
        lot.checkOut(t2.getTicketId());
        lot.checkOut(t3.getTicketId());

        printAvailability(lot);

        // ── Concurrency stress test ───────────────────────────────────────────
        System.out.println("\n--- Concurrent check-in stress test (20 cars) ---");

        ParkingLot smallLot = new ParkingLotBuilder("Stress-Test Lot")
                .floors(2)
                .slotsPerFloor(SpotType.MEDIUM, 8)   // only 16 spots for 20 threads
                .build();

        ExecutorService executor = Executors.newFixedThreadPool(20);
        List<Future<String>> futures = new ArrayList<>();
        List<String> issuedTickets  = new CopyOnWriteArrayList<>();

        for (int i = 1; i <= 20; i++) {
            final int idx = i;
            futures.add(executor.submit(() -> {
                try {
                    Vehicle v  = new Vehicle("TEST" + String.format("%04d", idx), VehicleType.CAR);
                    Ticket  tk = smallLot.checkIn(v);
                    issuedTickets.add(tk.getTicketId());
                    return "OK:" + tk.getTicketId();
                } catch (Exception e) {
                    return "FULL:" + e.getMessage();
                }
            }));
        }

        executor.shutdown();
        executor.awaitTermination(10, TimeUnit.SECONDS);

        int success = 0, full = 0;
        for (Future<String> f : futures) {
            try {
                String res = f.get();
                if (res.startsWith("OK")) success++;
                else                      full++;
                System.out.println("  " + res);
            } catch (ExecutionException e) {
                System.err.println("  ERROR: " + e.getCause().getMessage());
            }
        }
        System.out.printf("%nResult: %d checked in, %d rejected (lot had 16 spots)%n",
                success, full);

        // Check out all that made it
        for (String tid : issuedTickets) {
            smallLot.checkOut(tid);
        }
        printAvailability(smallLot);
    }

    private static void printAvailability(ParkingLot lot) {
        System.out.println("\nAvailability [" + lot.getName() + "]:");
        Map<SpotType, Long> av = lot.getAvailability();
        av.forEach((t, c) -> System.out.printf("  %-6s → %d free%n", t, c));
    }
}
