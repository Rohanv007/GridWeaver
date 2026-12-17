package com.gridweaver.statemachine;

import org.springframework.context.annotation.Configuration;
import org.springframework.statemachine.config.EnableStateMachineFactory;
import org.springframework.statemachine.config.StateMachineConfigurerAdapter;
import org.springframework.statemachine.config.builders.StateMachineStateConfigurer;
import org.springframework.statemachine.config.builders.StateMachineTransitionConfigurer;
import org.springframework.statemachine.guard.Guard;

@Configuration
@EnableStateMachineFactory
public class BatteryStateMachineConfig
        extends StateMachineConfigurerAdapter<BatteryState, GridEvent> {

    static final String BATTERY_SOC = "batterySoC";

    @Override
    public void configure(StateMachineStateConfigurer<BatteryState, GridEvent> states) throws Exception {
        states.withStates()
                .initial(BatteryState.IDLE)
                .states(java.util.EnumSet.allOf(BatteryState.class));
    }

    @Override
    public void configure(StateMachineTransitionConfigurer<BatteryState, GridEvent> transitions)
            throws Exception {
        Guard<BatteryState, GridEvent> canDischarge =
                context -> stateOfCharge(context) > 15.0;
        Guard<BatteryState, GridEvent> canCharge =
                context -> stateOfCharge(context) < 98.0;

        transitions
                .withExternal().source(BatteryState.IDLE).target(BatteryState.DISCHARGING)
                    .event(GridEvent.GRID_OVERLOAD).guard(canDischarge)
                .and()
                .withExternal().source(BatteryState.CHARGING).target(BatteryState.DISCHARGING)
                    .event(GridEvent.GRID_OVERLOAD).guard(canDischarge)
                .and()
                .withExternal().source(BatteryState.IDLE).target(BatteryState.CHARGING)
                    .event(GridEvent.SURPLUS_GENERATION).guard(canCharge)
                .and()
                .withExternal().source(BatteryState.DISCHARGING).target(BatteryState.CHARGING)
                    .event(GridEvent.SURPLUS_GENERATION).guard(canCharge)
                .and()
                .withExternal().source(BatteryState.CHARGING).target(BatteryState.IDLE)
                    .event(GridEvent.LOAD_NORMALIZED)
                .and()
                .withExternal().source(BatteryState.DISCHARGING).target(BatteryState.IDLE)
                    .event(GridEvent.LOAD_NORMALIZED)
                .and()
                .withExternal().source(BatteryState.IDLE).target(BatteryState.FAULT)
                    .event(GridEvent.NODE_FAULT)
                .and()
                .withExternal().source(BatteryState.CHARGING).target(BatteryState.FAULT)
                    .event(GridEvent.NODE_FAULT)
                .and()
                .withExternal().source(BatteryState.DISCHARGING).target(BatteryState.FAULT)
                    .event(GridEvent.NODE_FAULT)
                .and()
                .withExternal().source(BatteryState.FAULT).target(BatteryState.FAULT)
                    .event(GridEvent.NODE_FAULT)
                .and()
                .withExternal().source(BatteryState.FAULT).target(BatteryState.IDLE)
                    .event(GridEvent.FAULT_RECOVERED);
    }

    private static double stateOfCharge(
            org.springframework.statemachine.StateContext<BatteryState, GridEvent> context) {
        Double stateOfCharge = context.getExtendedState().get(BATTERY_SOC, Double.class);
        return stateOfCharge == null ? Double.NaN : stateOfCharge;
    }
}
