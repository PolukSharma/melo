package com.melo.auth;

import java.sql.Connection;
import java.sql.SQLException;

/** Replace with the team's DataSource::getConnection when integrating. */
@FunctionalInterface
public interface ConnectionFactory {
    Connection open() throws SQLException;
}
