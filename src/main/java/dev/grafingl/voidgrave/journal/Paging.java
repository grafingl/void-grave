package dev.grafingl.voidgrave.journal;

/** Splits the death log into pages, newest deaths first. */
public final class Paging {
    /** Deaths shown on one page of the log. */
    public static final int PER_PAGE = 2;

    private Paging() {}

    /** Number of pages for this many deaths; an empty log still has one (empty) page. */
    public static int pages(int records) {
        return Math.max(1, (records + PER_PAGE - 1) / PER_PAGE);
    }

    /** The nearest page that exists. */
    public static int clampPage(int page, int records) {
        return Math.max(0, Math.min(page, pages(records) - 1));
    }

    /**
     * Index, in the oldest-first list of records, of the first entry on a page. Entries on a page
     * go downwards from there: the page shows {@code first}, {@code first - 1}, ...
     */
    public static int firstIndex(int page, int records) {
        return records - 1 - page * PER_PAGE;
    }

    /** How many entries the page holds. */
    public static int countOn(int page, int records) {
        return Math.max(0, Math.min(PER_PAGE, firstIndex(page, records) + 1));
    }
}
