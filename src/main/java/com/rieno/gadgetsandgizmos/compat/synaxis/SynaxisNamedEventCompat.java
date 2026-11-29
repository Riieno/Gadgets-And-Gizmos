package com.rieno.gadgetsandgizmos.compat.synaxis;

// Preserve the consumer API while registering the shared Synaxis components once
public final class SynaxisNamedEventCompat{
    private SynaxisNamedEventCompat(){}
    public static final com.verr1.synaxis.foundation.cimulink.core.component.ComponentTypeId SEND_ID = com.rieno.gadgetsandgizmos.lib.compat.synaxis.SynaxisNamedEventCompat.SEND_ID;
    public static final com.verr1.synaxis.foundation.cimulink.core.component.ComponentTypeId RECEIVE_ID = com.rieno.gadgetsandgizmos.lib.compat.synaxis.SynaxisNamedEventCompat.RECEIVE_ID;
    public static final com.verr1.synaxis.foundation.cimulink.core.signal.InputPort SEND_VALUE = com.rieno.gadgetsandgizmos.lib.compat.synaxis.SynaxisNamedEventCompat.SEND_VALUE;
    public static final com.verr1.synaxis.foundation.cimulink.core.signal.InputPort SEND_PULSE = com.rieno.gadgetsandgizmos.lib.compat.synaxis.SynaxisNamedEventCompat.SEND_PULSE;
    public static final com.verr1.synaxis.foundation.cimulink.core.signal.OutputPort RECEIVE_VALUE = com.rieno.gadgetsandgizmos.lib.compat.synaxis.SynaxisNamedEventCompat.RECEIVE_VALUE;
    public static final com.verr1.synaxis.foundation.cimulink.core.signal.OutputPort RECEIVE_PULSE = com.rieno.gadgetsandgizmos.lib.compat.synaxis.SynaxisNamedEventCompat.RECEIVE_PULSE;
    public static void install(com.verr1.synaxis.foundation.cimulink.core.component.ComponentRegistry registry){
        com.rieno.gadgetsandgizmos.lib.compat.synaxis.SynaxisNamedEventCompat.install(registry);
    }
}
