package com.parking.service;

import com.parking.model.ParkingSpot;
import com.parking.model.SpotType;
import com.parking.strategy.FeeStrategy;
import com.parking.strategy.HourlyFeeStrategy;
import com.parking.strategy.NearestFloorAllocationStrategy;
import com.parking.strategy.SpotAllocationStrategy;

/**
 * Fluent builder for {@link ParkingLot}.
 *
 * Usage:
 * <pre>
 *   ParkingLot lot = new ParkingLotBuilder("City Centre Parking")
 *       .floors(3)
 *       .slotsPerFloor(SpotType.SMALL,  10)
 *       .slotsPerFloor(SpotType.MEDIUM, 20)
 *       .slotsPerFloor(SpotType.LARGE,   5)
 *       .build();
 * </pre>
 */
public class ParkingLotBuilder {

    private final String name;
    private int floors = 1;
    private int smallPerFloor  = 0;
    private int mediumPerFloor = 0;
    private int largePerFloor  = 0;

    private SpotAllocationStrategy allocationStrategy = new NearestFloorAllocationStrategy();
    private FeeStrategy            feeStrategy        = new HourlyFeeStrategy();

    public ParkingLotBuilder(String name) {
        this.name = name;
    }

    public ParkingLotBuilder floors(int floors) {
        this.floors = floors;
        return this;
    }

    public ParkingLotBuilder slotsPerFloor(SpotType type, int count) {
        switch (type) {
            case SMALL  -> smallPerFloor  = count;
            case MEDIUM -> mediumPerFloor = count;
            case LARGE  -> largePerFloor  = count;
        }
        return this;
    }

    public ParkingLotBuilder allocationStrategy(SpotAllocationStrategy strategy) {
        this.allocationStrategy = strategy;
        return this;
    }

    public ParkingLotBuilder feeStrategy(FeeStrategy strategy) {
        this.feeStrategy = strategy;
        return this;
    }

    public ParkingLot build() {
        ParkingLot lot = new ParkingLot(name, allocationStrategy, feeStrategy);

        for (int floor = 1; floor <= floors; floor++) {
            addSpots(lot, floor, SpotType.SMALL,  smallPerFloor,  "S");
            addSpots(lot, floor, SpotType.MEDIUM, mediumPerFloor, "M");
            addSpots(lot, floor, SpotType.LARGE,  largePerFloor,  "L");
        }
        return lot;
    }

    private void addSpots(ParkingLot lot, int floor, SpotType type, int count, String prefix) {
        for (int i = 1; i <= count; i++) {
            String id = String.format("F%d-%s%02d", floor, prefix, i);
            lot.addSpot(new ParkingSpot(id, floor, type));
        }
    }
}
