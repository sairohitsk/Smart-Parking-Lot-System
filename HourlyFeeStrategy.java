package com.parking.strategy;

import com.parking.model.VehicleType;

/**
 * Simple hourly billing: ceil to the next full hour, multiply by per-hour rate.
 *
 * Rates (INR/hr):
 *   MOTORCYCLE → ₹20
 *   CAR        → ₹50
 *   BUS        → ₹100
 */
public class HourlyFeeStrategy implements FeeStrategy {

    private static final double MOTORCYCLE_RATE = 20.0;
    private static final double CAR_RATE        = 50.0;
    private static final double BUS_RATE        = 100.0;

    @Override
    public double calculate(long durationMinutes, VehicleType vehicleType) {
        // Minimum 1 hour; round up any partial hour
        long hoursCharged = Math.max(1, (durationMinutes + 59) / 60);

        double rate = switch (vehicleType) {
            case MOTORCYCLE -> MOTORCYCLE_RATE;
            case CAR        -> CAR_RATE;
            case BUS        -> BUS_RATE;
        };

        return hoursCharged * rate;
    }
}
