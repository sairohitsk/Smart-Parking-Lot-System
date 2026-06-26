# Smart Parking Lot System — LLD

A Low-Level Design implementation of a Smart Parking Lot in Java.  
Covers spot allocation, check-in/check-out, fee calculation, and concurrency safety.

---

## Project Structure

```
src/
├── main/java/com/parking/
│   ├── model/
│   │   ├── VehicleType.java        # MOTORCYCLE | CAR | BUS
│   │   ├── SpotType.java           # SMALL | MEDIUM | LARGE
│   │   ├── Vehicle.java            # Immutable vehicle entity
│   │   ├── ParkingSpot.java        # Spot with AtomicBoolean occupancy
│   │   └── Ticket.java             # Parking session record
│   ├── strategy/
│   │   ├── FeeStrategy.java        # Interface
│   │   ├── HourlyFeeStrategy.java  # Hourly billing implementation
│   │   ├── SpotAllocationStrategy.java   # Interface
│   │   └── NearestFloorAllocationStrategy.java  # Lowest floor first
│   ├── service/
│   │   ├── ParkingLot.java         # Core orchestrator (thread-safe)
│   │   └── ParkingLotBuilder.java  # Fluent builder
│   ├── exception/
│   │   ├── ParkingLotFullException.java
│   │   └── InvalidTicketException.java
│   └── Main.java                   # Demo driver
└── test/java/com/parking/
    └── ParkingLotTest.java         # 8 standalone tests (no JUnit required)
```

---

## Design Decisions

### Data Model

| Entity        | Key Fields                                          |
|---------------|-----------------------------------------------------|
| `Vehicle`     | `licensePlate` (PK), `VehicleType`                 |
| `ParkingSpot` | `spotId`, `floor`, `SpotType`, `AtomicBoolean occupied` |
| `Ticket`      | `ticketId`, `vehicle`, `spot`, `checkInTime`, `checkOutTime`, `fee` |

**SpotType ↔ VehicleType mapping:**

| VehicleType  | SpotType |
|--------------|----------|
| MOTORCYCLE   | SMALL    |
| CAR          | MEDIUM   |
| BUS          | LARGE    |

---

### Spot Allocation Algorithm — `NearestFloorAllocationStrategy`

```
Given: list of available spots for the required SpotType

1. Filter spots where isAvailable() == true
2. Sort by (floor ASC, spotId ASC)
3. Return the first match
4. CAS-claim it atomically (tryOccupy)
   → if another thread beat us, retry from step 1
```

**Why CAS instead of a global lock?**  
A `synchronized` block on the whole lot would serialise all check-ins.  
`AtomicBoolean.compareAndSet(false, true)` lets threads compete per-spot with no lock held; only the single "retry on conflict" path pays extra cost, and conflicts are rare.

---

### Fee Calculation — `HourlyFeeStrategy`

```
hours_charged = max(1, ceil(duration_minutes / 60))

rate (INR/hr):
  MOTORCYCLE → ₹20
  CAR        → ₹50
  BUS        → ₹100

fee = hours_charged × rate
```

Swap in any `FeeStrategy` implementation (peak-hour pricing, daily cap, etc.) without changing `ParkingLot`.

---

### Concurrency Handling

| Concern                          | Solution                                                   |
|----------------------------------|------------------------------------------------------------|
| Two threads claim the same spot  | `AtomicBoolean.compareAndSet` — only one wins; loser retries |
| Duplicate check-in same plate    | `ConcurrentHashMap.putIfAbsent` guard in `checkIn`         |
| Ticket map (active/history)      | `ConcurrentHashMap` + `CopyOnWriteArrayList`               |
| Spot list per type               | `Collections.synchronizedList` wrapper                     |

No global lock — the system scales horizontally by spot.

---

### Design Patterns Used

| Pattern   | Where                                                      |
|-----------|------------------------------------------------------------|
| Strategy  | `FeeStrategy`, `SpotAllocationStrategy` — swap algorithms at runtime |
| Builder   | `ParkingLotBuilder` — fluent, readable lot construction    |
| Factory   | `SpotType.fromVehicleType()` — maps vehicle → spot type    |

---

## How to Run

### Compile

```bash
find src -name "*.java" > sources.txt
mkdir -p out
javac --enable-preview --release 21 -d out @sources.txt
```

### Run Demo

```bash
java --enable-preview -cp out com.parking.Main
```

### Run Tests

```bash
java --enable-preview -cp out com.parking.ParkingLotTest
```

Expected: **8 passed, 0 failed**

---

## Sample Output

```
=== Smart Parking Lot System ===

Lot created: Metro Mall Parking

Availability [Metro Mall Parking]:
  SMALL  → 15 free
  MEDIUM → 30 free
  LARGE  → 6 free

--- Sequential check-in / check-out ---
[CHECK-IN]  MH12AB1234 → spot F1-M01 (floor 1)
[CHECK-IN]  KA01XY9999 → spot F1-S01 (floor 1)
[CHECK-IN]  DL09BUS001 → spot F1-L01 (floor 1)

[CHECK-OUT] MH12AB1234 | duration=0 min | fee=₹50.00
[CHECK-OUT] KA01XY9999 | duration=0 min | fee=₹20.00
[CHECK-OUT] DL09BUS001 | duration=0 min | fee=₹100.00

--- Concurrent check-in stress test (20 cars) ---
Result: 16 checked in, 4 rejected (lot had 16 spots)
```

---

## Extending the System

- **New vehicle type** → add to `VehicleType`, add `SpotType` mapping, add rate in `HourlyFeeStrategy`
- **Peak-hour pricing** → implement `FeeStrategy` and inject via `ParkingLotBuilder.feeStrategy(...)`
- **Custom allocation** → implement `SpotAllocationStrategy` (e.g. distribute across floors for load balancing)
- **Persistence** → replace in-memory maps with a JPA repository; `Ticket` and `ParkingSpot` map cleanly to DB tables
- **REST API** → wrap `ParkingLot.checkIn` / `checkOut` in Spring Boot controllers
