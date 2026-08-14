package com.cinema.common;

import com.cinema.exception.BadRequestException;
import com.cinema.exception.DuplicateResourceException;
import com.cinema.exception.ResourceInUseException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.sql.SQLException;
import java.util.function.Supplier;

@Component
public class DatabaseExceptionHandler {

    public void execute(Runnable action) {
        execute(() -> {
            action.run();
            return null;
        });
    }

    public <T> T execute(Supplier<T> action) {
        try {
            return action.get();
        } catch (org.springframework.dao.DataAccessException e) {
            Throwable rootCause = e.getRootCause();
            if (rootCause instanceof SQLException sqlEx) {
                String sqlState = sqlEx.getSQLState();
                if ("45000".equals(sqlState)) {
                    throw new com.cinema.exception.ScheduleConflictException("Showtime overlaps an existing showtime in this room.");
                }
                int errorCode = sqlEx.getErrorCode();
                String msg = sqlEx.getMessage();
                if (errorCode == 1451) {
                    throw new ResourceInUseException("Cannot delete resource because it is referenced by other records.");
                } else if (errorCode == 1062) {
                    String cleanMessage = "Resource already exists.";
                    if (msg.contains("uq_seat_room_code")) {
                        cleanMessage = "Seat code already exists in this room.";
                    } else if (msg.contains("uq_room_cinema_name")) {
                        cleanMessage = "Room name already exists in this cinema.";
                    }
                    throw new DuplicateResourceException(cleanMessage);
                } else if (errorCode == 3819) {
                    throw new BadRequestException("Data validation failed (CHECK constraint violation).");
                }
            }
            throw e;
        }
    }
}