package com.parking.model;

import java.time.Instant;

public class Ticket {
    private final String     ticketId;
    private final Vehicle    vehicle;
    private final ParkingSpot spot;
    private final Instant    checkInTime;
    private volatile Instant checkOutTime;
    private volatile double  fee;

    public Ticket(String ticketId, Vehicle vehicle, ParkingSpot spot, Instant checkInTime) {
        this.ticketId    = ticketId;
        this.vehicle     = vehicle;
        this.spot        = spot;
        this.checkInTime = checkInTime;
    }

    public void closeTicket(Instant checkOutTime, double fee) {
        this.checkOutTime = checkOutTime;
        this.fee          = fee;
    }

    public boolean isClosed() { return checkOutTime != null; }

    public String    getTicketId()    { return ticketId; }
    public Vehicle   getVehicle()     { return vehicle; }
    public ParkingSpot getSpot()      { return spot; }
    public Instant   getCheckInTime() { return checkInTime; }
    public Instant   getCheckOutTime(){ return checkOutTime; }
    public double    getFee()         { return fee; }

    @Override
    public String toString() {
        return String.format(
            "Ticket[id=%s, plate=%s, spot=%s, in=%s, out=%s, fee=%.2f]",
            ticketId, vehicle.getLicensePlate(), spot.getSpotId(),
            checkInTime, checkOutTime, fee);
    }
}
