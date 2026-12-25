package com.dentalfront;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.dropwizard.core.Configuration;
import io.dropwizard.db.DataSourceFactory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public class AppConfiguration extends Configuration {
    @Valid
    @NotNull
    @JsonProperty
    private DataSourceFactory database = new DataSourceFactory();

    @JsonProperty
    private boolean secureCookies = true;

    public DataSourceFactory database() {
        return database;
    }

    /** Off only for a trial on one's own computer without HTTPS. */
    public boolean secureCookies() {
        return secureCookies;
    }
}
