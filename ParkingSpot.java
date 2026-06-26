package com.parking.model;

import java.util.concurrent.atomic.AtomicBoolean;

public class ParkingSpot {
    private final String spotId;
    private final int floor;
    private final SpotType spotType;
    private final AtomicBoolean occupied;

    public ParkingSpot(String spotId, int floor, SpotType spotType) {
        this.spotId   = spotId;
        this.floor    = floor;
        this.spotType = spotType;
        this.occupied = new AtomicBoolean(false);
    }

    /** Thread-safe CAS: returns true only if we successfully claimed the spot. */
    public boolean tryOccupy() {
        return occupied.compareAndSet(false, true);
    }

    public void free() {
        occupied.set(false);
    }

    public boolean isAvailable() { return !occupied.get(); }
    public String  getSpotId()   { return spotId; }
    public int     getFloor()    { return floor; }
    public SpotType getSpotType(){ return spotType; }

    @Override
    public String toString() {
        return String.format("Spot[id=%s, floor=%d, type=%s, available=%b]",
                spotId, floor, spotType, isAvailable());
    }
}
