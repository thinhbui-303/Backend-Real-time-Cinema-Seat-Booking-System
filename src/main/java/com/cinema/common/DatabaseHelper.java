package com.cinema.common;

import org.springframework.dao.DataAccessException;
import java.sql.SQLException;

public class DatabaseHelper {

    public static boolean isDuplicateKeyError(Exception e) {
        if (e instanceof DataAccessException) {
            Throwable rootCause = ((DataAccessException) e).getRootCause();
            if (rootCause instanceof SQLException) {
                return ((SQLException) rootCause).getErrorCode() == 1062;
            }
        }
        return false;
    }
}
