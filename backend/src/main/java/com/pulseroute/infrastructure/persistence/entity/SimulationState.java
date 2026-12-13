package com.pulseroute.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "simulation_state")
public class SimulationState {

    @Id
    @Column(name = "id", nullable = false)
    private Integer id = 1;

    @Column(name = "demo_profile", length = 32, nullable = false)
    private String demoProfile = "default";

    @Column(name = "random_seed", nullable = false)
    private int randomSeed = 42;

    @Column(name = "simulated_time", nullable = false)
    private Instant simulatedTime;

    @Column(name = "running", nullable = false)
    private boolean running = false;

    @Column(name = "speed_multiplier", nullable = false)
    private double speedMultiplier = 1.0;

    @Column(name = "active_crisis", length = 64)
    private String activeCrisis;

    @Column(name = "tick_count", nullable = false)
    private int tickCount = 0;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public SimulationState() {
    }

    public SimulationState(Integer id, String demoProfile, int randomSeed, Instant simulatedTime,
                           boolean running, double speedMultiplier, String activeCrisis,
                           int tickCount, Instant updatedAt) {
        this.id = id;
        this.demoProfile = demoProfile;
        this.randomSeed = randomSeed;
        this.simulatedTime = simulatedTime;
        this.running = running;
        this.speedMultiplier = speedMultiplier;
        this.activeCrisis = activeCrisis;
        this.tickCount = tickCount;
        this.updatedAt = updatedAt;
    }

    public Integer getId() { return id; }
    public void setId(Integer id) { this.id = id; }
    public String getDemoProfile() { return demoProfile; }
    public void setDemoProfile(String demoProfile) { this.demoProfile = demoProfile; }
    public int getRandomSeed() { return randomSeed; }
    public void setRandomSeed(int randomSeed) { this.randomSeed = randomSeed; }
    public Instant getSimulatedTime() { return simulatedTime; }
    public void setSimulatedTime(Instant simulatedTime) { this.simulatedTime = simulatedTime; }
    public boolean isRunning() { return running; }
    public void setRunning(boolean running) { this.running = running; }
    public double getSpeedMultiplier() { return speedMultiplier; }
    public void setSpeedMultiplier(double speedMultiplier) { this.speedMultiplier = speedMultiplier; }
    public String getActiveCrisis() { return activeCrisis; }
    public void setActiveCrisis(String activeCrisis) { this.activeCrisis = activeCrisis; }
    public int getTickCount() { return tickCount; }
    public void setTickCount(int tickCount) { this.tickCount = tickCount; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
