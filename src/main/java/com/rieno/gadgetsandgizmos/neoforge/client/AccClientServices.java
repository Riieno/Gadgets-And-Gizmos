package com.rieno.gadgetsandgizmos.neoforge.client;

// Start services shared by the controller editor in either distribution
public final class AccClientServices{
    private AccClientServices(){}
    public static void start(){
        ClientDocumentation.start();
        com.rieno.gadgetsandgizmos.neoforge.ControllerGraphWebServer.startClient(
                ClientSharedGraphs.directory(), ClientSharedGraphs::metadata);
    }
}
