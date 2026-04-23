package com.coffeesprout.slimschakelen.prices;

import io.smallrye.common.annotation.RunOnVirtualThread;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import org.jboss.logging.Logger;

@Path("/prices")
public class PricesResource {

    private static final Logger LOG = Logger.getLogger(PricesResource.class);

    @Inject PricesService service;

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @RunOnVirtualThread
    public PricesResponse getPrices(@QueryParam("date") String date,
                                    @QueryParam("usageType") String usageType) {
        LOG.infof("GET /prices date=%s usageType=%s on %s", date, usageType, Thread.currentThread());
        return service.getPrices(date, usageType);
    }
}
