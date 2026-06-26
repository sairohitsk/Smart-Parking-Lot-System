package com.parking.strategy;

import com.parking.model.ParkingSpot;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Prefers spots on the lowest-numbered floor first (closest to the entrance).
 * Within the same floor, prefers the spot whose ID sorts lexicographically
 * earliest — giving a deterministic ordering.
 */
public class NearestFloorAllocationStrategy implements SpotAllocationStrategy {

    @Override
    public Optional<ParkingSpot> allocate(List<ParkingSpot> availableSpots) {
        return availableSpots.stream()
                .filter(ParkingSpot::isAvailable)
                .min(Comparator.comparingInt(ParkingSpot::getFloor)
                               .thenComparing(ParkingSpot::getSpotId));
    }
}
