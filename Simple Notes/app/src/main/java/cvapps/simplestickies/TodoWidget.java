package cvapps.simplestickies;

/** The checklist widget. Same engine as {@link NoteWidget}; only its picker and preview differ. */
public class TodoWidget extends NoteWidget {
    /** The same list widget with other starting heights; see {@link NoteWidget.Rows1}. */
    public static class Rows1 extends TodoWidget {
    }

    public static class Rows3 extends TodoWidget {
    }

    public static class Rows4 extends TodoWidget {
    }
}
