package com.melo.jobs;

import com.melo.explore.ChartRefreshJob;
import com.melo.search.MetadataRefreshJob;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

/** Starts the existing schedules once and stops them on application shutdown. */
@WebListener
public final class JobsBootstrap implements ServletContextListener {
    @Override
    public void contextInitialized(ServletContextEvent event) {
        try {
            ChartRefreshJob.start();
            MetadataRefreshJob.start();
        } catch (RuntimeException | Error e) {
            MetadataRefreshJob.stop();
            ChartRefreshJob.stop();
            throw e;
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) {
        MetadataRefreshJob.stop();
        ChartRefreshJob.stop();
    }
}
