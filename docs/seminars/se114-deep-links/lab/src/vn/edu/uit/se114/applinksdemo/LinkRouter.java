package vn.edu.uit.se114.applinksdemo;

import java.net.URI;
import java.net.URISyntaxException;

final class LinkRouter {
    static final String ACTION_MAIN = "android.intent.action.MAIN";
    static final String ACTION_VIEW = "android.intent.action.VIEW";
    static final String EVENT_LINK = "se114demo://event/114";
    static final String UNKNOWN_LINK = "se114demo://event/999";
    static final int MAX_URI_LENGTH = 512;

    enum Route { HOME, EVENT, REJECTED }

    static Route resolve(String action, String uri, String appLinkHost) {
        if (ACTION_MAIN.equals(action) && uri == null) {
            return Route.HOME;
        }
        if (!ACTION_VIEW.equals(action) || uri == null || uri.length() > MAX_URI_LENGTH) {
            return Route.REJECTED;
        }

        final URI parsed;
        try {
            parsed = new URI(uri);
        } catch (URISyntaxException invalidUri) {
            return Route.REJECTED;
        }
        if (parsed.getRawQuery() != null || parsed.getRawFragment() != null) {
            return Route.REJECTED;
        }

        String scheme = parsed.getScheme();
        String authority = parsed.getRawAuthority();
        String path = parsed.getRawPath();
        if ("se114demo".equals(scheme) && "event".equals(authority) && "/114".equals(path)) {
            return Route.EVENT;
        }
        // The optional web filter claims both web schemes. This app serves a local screen.
        if (appLinkHost != null && !appLinkHost.isEmpty()
                && ("https".equals(scheme) || "http".equals(scheme))
                && appLinkHost.equals(authority) && "/events/114".equals(path)) {
            return Route.EVENT;
        }
        return Route.REJECTED;
    }

    private LinkRouter() {}
}
