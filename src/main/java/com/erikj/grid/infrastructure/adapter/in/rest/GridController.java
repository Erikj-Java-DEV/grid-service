package com.erikj.grid.infrastructure.adapter.in.rest;

import com.erikj.grid.application.model.SaveGridResult;
import com.erikj.grid.application.port.in.ResolveGridUseCase;
import com.erikj.grid.application.port.in.SaveGridUseCase;
import com.erikj.grid.infrastructure.adapter.in.rest.dto.ResolvedGridResponse;
import com.erikj.grid.infrastructure.adapter.in.rest.dto.SavedGridResponse;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/grids/{gridId}", produces = MediaType.APPLICATION_JSON_VALUE)
public class GridController {

    private final SaveGridUseCase saveGridUseCase;
    private final ResolveGridUseCase resolveGridUseCase;

    public GridController(SaveGridUseCase saveGridUseCase, ResolveGridUseCase resolveGridUseCase) {
        this.saveGridUseCase = saveGridUseCase;
        this.resolveGridUseCase = resolveGridUseCase;
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<SavedGridResponse> saveGrid(
            @PathVariable("gridId") String gridId, @RequestBody JsonNode body
    ) {
        SaveGridResult result = saveGridUseCase.saveGrid(GridRequestMapper.toCommand(gridId, body));
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(SavedGridResponse.from(result.grid()));
    }

    @GetMapping
    public ResponseEntity<ResolvedGridResponse> getGrid(
            @PathVariable("gridId") String gridId, @RequestParam(name = "at", required = false) String at
    ) {
        GridRequestMapper.validateGridId(gridId);
        ResolvedGridResponse response = ResolvedGridResponse.from(
                resolveGridUseCase.resolveGrid(gridId, GridRequestMapper.parseAt(at)));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
    }
}
