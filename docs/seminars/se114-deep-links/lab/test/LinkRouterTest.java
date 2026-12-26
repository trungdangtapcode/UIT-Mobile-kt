package vn.edu.uit.se114.applinksdemo;

public final class LinkRouterTest {
    private static int checked;

    public static void main(String[] args) {
        expect(LinkRouter.Route.HOME, LinkRouter.ACTION_MAIN, null, "");
        expect(LinkRouter.Route.EVENT, LinkRouter.ACTION_VIEW, LinkRouter.EVENT_LINK, "");
        expect(LinkRouter.Route.REJECTED, LinkRouter.ACTION_VIEW, LinkRouter.UNKNOWN_LINK, "");
        expect(LinkRouter.Route.REJECTED, LinkRouter.ACTION_VIEW, null, "");
        expect(LinkRouter.Route.REJECTED, "android.intent.action.SEND", LinkRouter.EVENT_LINK, "");
        expect(LinkRouter.Route.REJECTED, LinkRouter.ACTION_VIEW, "se114demo://other/114", "");
        expect(LinkRouter.Route.REJECTED, LinkRouter.ACTION_VIEW, "se114demo://event:443/114", "");
        expect(LinkRouter.Route.REJECTED, LinkRouter.ACTION_VIEW, "se114demo://user@event/114", "");
        expect(LinkRouter.Route.REJECTED, LinkRouter.ACTION_VIEW, "se114demo://event/%31%31%34", "");
        expect(LinkRouter.Route.REJECTED, LinkRouter.ACTION_VIEW, "se114demo://event/114?override=1", "");
        expect(LinkRouter.Route.REJECTED, LinkRouter.ACTION_VIEW, "se114demo://event/114#other", "");
        expect(LinkRouter.Route.REJECTED, LinkRouter.ACTION_VIEW, "se114demo://event/%ZZ", "");
        expect(LinkRouter.Route.REJECTED, LinkRouter.ACTION_VIEW, "https://demo.example/events/114", "");
        expect(LinkRouter.Route.EVENT, LinkRouter.ACTION_VIEW, "https://demo.example/events/114", "demo.example");
        expect(LinkRouter.Route.EVENT, LinkRouter.ACTION_VIEW, "http://demo.example/events/114", "demo.example");
        expect(LinkRouter.Route.REJECTED, LinkRouter.ACTION_VIEW, "https://demo.example/events/999", "demo.example");
        expect(LinkRouter.Route.REJECTED, LinkRouter.ACTION_VIEW, "https://other.demo.example/events/114", "demo.example");
        expect(LinkRouter.Route.REJECTED, LinkRouter.ACTION_VIEW, "https://demo.example@other.example/events/114", "demo.example");
        expect(LinkRouter.Route.REJECTED, LinkRouter.ACTION_VIEW, "https://demo.example:444/events/114", "demo.example");
        System.out.printf("Passed %d real LinkRouter cases.%n", checked);
    }

    private static void expect(LinkRouter.Route expected, String action, String uri, String host) {
        LinkRouter.Route actual = LinkRouter.resolve(action, uri, host);
        if (actual != expected) {
            throw new AssertionError(uri + ": expected " + expected + ", got " + actual);
        }
        checked++;
    }
}
