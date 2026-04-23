package com.coffeesprout.slimschakelen.prices;

import com.coffeesprout.slimschakelen.optimalwindow.exceptions.DeadlineBeyondHorizonException;
import com.coffeesprout.slimschakelen.optimalwindow.exceptions.DurationExceedsWindowException;
import com.coffeesprout.slimschakelen.prices.exceptions.EnergyZeroUnavailableException;
import com.coffeesprout.slimschakelen.prices.exceptions.HorizonExceededException;
import com.coffeesprout.slimschakelen.prices.exceptions.InvalidRequestException;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

@Provider
public class PricesExceptionMapper implements ExceptionMapper<RuntimeException> {

    private static final int HTTP_UNPROCESSABLE_ENTITY = 422;

    @Override
    public Response toResponse(RuntimeException ex) {
        if (ex instanceof InvalidRequestException ire) {
            return build(Response.Status.BAD_REQUEST.getStatusCode(),
                         new ErrorResponse(ire.errorId(), ire.getMessage()));
        }
        if (ex instanceof HorizonExceededException hee) {
            return build(Response.Status.NOT_FOUND.getStatusCode(),
                         new ErrorResponse("horizon_exceeded", hee.getMessage()));
        }
        if (ex instanceof DeadlineBeyondHorizonException dbh) {
            return build(HTTP_UNPROCESSABLE_ENTITY,
                         new ErrorResponse("horizon_exceeded", null, dbh.knownUntil()));
        }
        if (ex instanceof DurationExceedsWindowException dew) {
            return build(HTTP_UNPROCESSABLE_ENTITY,
                         new ErrorResponse("duration_exceeds_window", dew.getMessage()));
        }
        if (ex instanceof EnergyZeroUnavailableException eue) {
            return build(Response.Status.BAD_GATEWAY.getStatusCode(),
                         new ErrorResponse("upstream_unavailable", eue.getMessage()));
        }
        // Not ours — let Quarkus handle it (returns 500 with default body)
        throw ex;
    }

    private Response build(int status, ErrorResponse body) {
        return Response.status(status)
            .type(MediaType.APPLICATION_JSON)
            .entity(body)
            .build();
    }
}
