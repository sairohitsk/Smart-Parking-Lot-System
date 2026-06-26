package com.parking.service;

import com.parking.exception.InvalidTicketException;
import com.parking.exception.ParkingLotFullException;
import com.parking.model.*;
import com.parking.strategy.FeeStrategy;
import com.parking.strategy.SpotAllocationStrategy;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/**
 * ParkingLot — thread-safe core service.
 *
 * Responsibilities:
 *  • Maintain the registry of all spots (grouped by SpotType)
 *  • Handle check-in / check-out with proper concurrency guards
 *  • Delegate spot selection to SpotAllocationStrategy
 *  • Delegate fee calculation to FeeStrategy
 */
public class ParkingLot {

    private final String name;

    // SpotType → list of all spots (available + occupied)
    private final Map<SpotType, List<ParkingSpot>> spotsByType = new EnumMap<>(SpotType.class);

    // ticketId → active Ticket
    private final Map<String, Ticket> activeTickets = new ConcurrentHashMap<>();

    // plate → ticketId  (to prevent double check-in)
    private final Map<String, String> plateToTicket = new ConcurrentHashMap<>();

    // completed tickets
    private final List<Ticket> ticketHistory = Collections.synchronizedList(new ArrayList<>());

    private final SpotAllocationStrategy allocationStrategy;
    private final FeeStrategy            feeStrategy;
    private final AtomicInteger          ticketCounter = new AtomicInteger(0);

    public ParkingLot(String name,
                      SpotAllocationStrategy allocationStrategy,
                      FeeStrategy feeStrategy) {
        this.name               = name;
        this.allocationStrategy = allocationStrategy;
        this.feeStrategy        = feeStrategy;

        for (SpotType t : SpotType.values()) {
            spotsByType.put(t, Collections.synchronizedList(new ArrayList<>()));
        }
    }

    // ── Spot management ──────────────────────────────────────────────────────

    public void addSpot(ParkingSpot spot) {
        spotsByType.get(spot.getSpotType()).add(spot);
    }

    // ── Check-in ─────────────────────────────────────────────────────────────

    /**
     * Atomically allocates a spot and issues a ticket.
     *
     * @throws ParkingLotFullException   if no matching spot is free
     * @throws IllegalStateException     if the vehicle is already parked
     */
    public Ticket checkIn(Vehicle vehicle) {
        String plate = vehicle.getLicensePlate();
        if (plateToTicket.containsKey(plate)) {
            throw new IllegalStateException(
                "Vehicle " + plate + " is already checked in (ticket: "
                + plateToTicket.get(plate) + ")");
        }

        SpotType required = SpotType.fromVehicleType(vehicle.getType());
        List<ParkingSpot> candidates = spotsByType.get(required);

        // Keep trying until we win a CAS or exhaust candidates
        while (true) {
            Optional<ParkingSpot> choice = allocationStrategy.allocate(candidates);
            if (choice.isEmpty()) {
                throw new ParkingLotFullException(
                    "No " + required + " spot available for " + plate);
            }

            ParkingSpot spot = choice.get();
            if (spot.tryOccupy()) {           // atomic claim
                String ticketId = generateTicketId();
                Ticket ticket   = new Ticket(ticketId, vehicle, spot, Instant.now());
                activeTickets.put(ticketId, ticket);
                plateToTicket.put(plate, ticketId);
                System.out.printf("[CHECK-IN]  %s → spot %s (floor %d)%n",
                        plate, spot.getSpotId(), spot.getFloor());
                return ticket;
            }
            // Another thread beat us to this spot — retry
        }
    }

    // ── Check-out ────────────────────────────────────────────────────────────

    /**
     * Releases the spot and calculates the fee.
     *
     * @throws InvalidTicketException if the ticketId is unknown or already closed
     */
    public Ticket checkOut(String ticketId) {
        Ticket ticket = activeTickets.remove(ticketId);
        if (ticket == null) {
            throw new InvalidTicketException("No active ticket found: " + ticketId);
        }

        Instant checkOut      = Instant.now();
        long    durationMins  = ChronoUnit.MINUTES.between(ticket.getCheckInTime(), checkOut);
        double  fee           = feeStrategy.calculate(durationMins, ticket.getVehicle().getType());

        ticket.closeTicket(checkOut, fee);
        ticket.getSpot().free();
        plateToTicket.remove(ticket.getVehicle().getLicensePlate());
        ticketHistory.add(ticket);

        System.out.printf("[CHECK-OUT] %s | duration=%d min | fee=₹%.2f%n",
                ticket.getVehicle().getLicensePlate(), durationMins, fee);
        return ticket;
    }

    // ── Availability query ────────────────────────────────────────────────────

    public Map<SpotType, Long> getAvailability() {
        Map<SpotType, Long> result = new EnumMap<>(SpotType.class);
        spotsByType.forEach((type, spots) ->
            result.put(type, spots.stream().filter(ParkingSpot::isAvailable).count()));
        return result;
    }

    public int totalActiveTickets()   { return activeTickets.size(); }
    public List<Ticket> getHistory()  { return Collections.unmodifiableList(ticketHistory); }
    public String getName()           { return name; }

    // ── Internal helpers ─────────────────────────────────────────────────────

    private String generateTicketId() {
        return String.format("TKT-%06d", ticketCounter.incrementAndGet());
    }
}
