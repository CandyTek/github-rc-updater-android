package com.rc.updater;

import java.io.IOException;

/** A single request per check, with an optional publisher-supplied index on API failure. */
final class ReleaseSource {
    final String repo, prefix, page;
    final UpdateHttp.Source http;
    final String[] abis, editions;
    long retryAt;

    ReleaseSource(String repo, String prefix, String[] abis, UpdateHttp.Source http) {
        this(repo, prefix, abis, http, Catalog.EDITIONS);
    }

    ReleaseSource(String repo, String prefix, String[] abis, UpdateHttp.Source http, String[] editions) {
        this.repo = repo;
        this.prefix = prefix;
        this.abis = abis;
        this.editions = editions;
        this.http = http;
        page = "https://github.com/" + repo + "/releases";
    }

    static final class Unavailable extends IOException {}

    Release check(boolean preview, boolean fallback, long blockedUntil) throws IOException {
        retryAt = blockedUntil;
        if (blockedUntil <= System.currentTimeMillis()) {
            retryAt = 0;
            try {
                String api = "https://api.github.com/repos/" + repo + "/releases"
                        + (preview ? "?per_page=20" : "/latest");
                return fetch(api, preview);
            } catch (IOException failure) {
                if (failure instanceof UpdateHttp.Status) retryAt = ((UpdateHttp.Status) failure).retryAt;
                if (!fallback) throw failure;
            }
        } else if (!fallback) {
            throw new Unavailable();
        }
        // This file is attached to the latest stable release. It can contain both channels.
        return fetch(page + "/latest/download/updates.json", preview);
    }

    private Release fetch(String url, boolean preview) throws IOException {
        String json;
        try {
            json = UpdateHttp.read(http, url);
        } catch (UpdateHttp.Status failure) {
            // GitHub returns 404 on /latest until the first stable release is published.
            if (failure.code == 404) throw new Unavailable();
            throw failure;
        }
        Release r = Release.parse(json, repo, prefix, preview, abis, editions);
        if (r == null) throw new Unavailable();
        return r;
    }
}
