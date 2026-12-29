package com.erikj.grid.infrastructure.adapter.in.rest.error;

import com.erikj.grid.application.exception.GridNotFoundException;
import com.erikj.grid.application.exception.GridNotPublishedException;
import com.erikj.grid.application.exception.StockServiceException;
import com.erikj.grid.application.exception.UnknownProductsException;
import com.erikj.grid.domain.exception.InvalidPublicationWindowException;
import com.erikj.grid.infrastructure.adapter.in.rest.GridController;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = GridController.class)
public class GridExceptionHandler {

    private static final Logger LOGGER = LoggerFactory.getLogger(GridExceptionHandler.class);

    @ExceptionHandler(InvalidRequestException.class)
    public ResponseEntity<ApiErrorResponse> invalidRequest(InvalidRequestException exception) {
        return error(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> unreadableRequest() {
        return error(HttpStatus.BAD_REQUEST, "Invalid or missing JSON body");
    }

    @ExceptionHandler({UnknownProductsException.class, InvalidPublicationWindowException.class})
    public ResponseEntity<ApiErrorResponse> inconsistentDefinition(RuntimeException exception) {
        return error(HttpStatus.UNPROCESSABLE_ENTITY, exception.getMessage());
    }

    @ExceptionHandler({GridNotFoundException.class, GridNotPublishedException.class})
    public ResponseEntity<ApiErrorResponse> gridNotAvailable(RuntimeException exception) {
        return error(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(StockServiceException.class)
    public ResponseEntity<ApiErrorResponse> unexpectedStockFailure(StockServiceException exception) {
        LOGGER.warn("Unexpected stock service failure: {}", exception.getMessage());
        return error(HttpStatus.BAD_GATEWAY, "Invalid stock service response");
    }

    private ResponseEntity<ApiErrorResponse> error(HttpStatus status, String info) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore()).body(new ApiErrorResponse(info));
    }
}
