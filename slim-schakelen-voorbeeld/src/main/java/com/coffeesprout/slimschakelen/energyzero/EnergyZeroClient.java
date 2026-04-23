package com.coffeesprout.slimschakelen.energyzero;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.QueryParam;
import org.eclipse.microprofile.rest.client.inject.RegisterRestClient;

@Path("/v1/energyprices")
@RegisterRestClient(configKey = "energyzero")
public interface EnergyZeroClient {

    @GET
    EnergyZeroResponse getPrices(
        @QueryParam("fromDate") String fromDate,
        @QueryParam("tillDate") String tillDate,
        @QueryParam("interval") int interval,
        @QueryParam("usageType") int usageType,
        @QueryParam("inclBtw") boolean inclBtw);
}
