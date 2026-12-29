package com.erikj.grid.application.port.in;

import com.erikj.grid.application.model.SaveGridCommand;
import com.erikj.grid.application.model.SaveGridResult;

public interface SaveGridUseCase {

    SaveGridResult saveGrid(SaveGridCommand command);
}
