package com.coffeesprout.slimschakelen.optimalwindow;

import io.smallrye.common.annotation.RunOnVirtualThread;

import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import org.jboss.logging.Logger;

@Path("/optimal-window")
public class OptimalWindowResource {

    private static final Logger LOG = Logger.getLogger(OptimalWindowResource.class);

    @Inject OptimalWindowService service;

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @RunOnVirtualThread
    public OptimalWindowResponse getOptimalWindow(
            @QueryParam("durationHours") String durationHours,
            @QueryParam("deadline") String deadline,
            @QueryParam("usageType") String usageType) {
        LOG.infof("GET /optimal-window durationHours=%s deadline=%s usageType=%s on %s",
                  durationHours, deadline, usageType, Thread.currentThread());
        return service.find(durationHours, deadline, usageType);
    }
}
