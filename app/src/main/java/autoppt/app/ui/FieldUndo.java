package autoppt.app.ui;

import java.awt.AWTEvent;
import java.awt.EventQueue;
import javax.swing.JComponent;
import javax.swing.text.JTextComponent;
import javax.swing.undo.CompoundEdit;
import javax.swing.undo.UndoManager;
import javax.swing.undo.UndoableEdit;

/**
 * Undo and redo of the typing in one text field, on its {@link UndoKeys}, up to {@value #LIMIT}
 * steps. The changes one key press or click makes, such as a paste over selected text, are one
 * step. The keys are taken by the field even when it has nothing to undo, so they never reach the
 * window's undo of the service. After the app itself writes the field, {@link #forget} drops its
 * history. Added 2026-12-25, u4-service-builder code-generation, Step 20 feedback.
 */
public final class FieldUndo {

  static final int LIMIT = 50;

  private static final String PROPERTY = "autoppt.fieldUndo";

  private final UndoManager manager = new UndoManager();

  /** The step still taking edits, and the event it was opened in. */
  private CompoundEdit step;

  private AWTEvent stepEvent;
  private boolean paused;

  private FieldUndo() {
    manager.setLimit(LIMIT);
  }

  /** Gives the field undo and redo on this computer's keys. */
  public static void install(JTextComponent field) {
    install(field, UndoKeys.platform());
  }

  static void install(JTextComponent field, UndoKeys keys) {
    FieldUndo history = new FieldUndo();
    field.getDocument().addUndoableEditListener(event -> history.add(event.getEdit()));
    field.putClientProperty(PROPERTY, history);
    keys.bind(field, JComponent.WHEN_FOCUSED, history::undo, history::redo);
  }

  /** Drops the field's history; inside {@link #unrecorded} it is kept. */
  public static void forget(JTextComponent field) {
    if (field.getClientProperty(PROPERTY) instanceof FieldUndo history && !history.paused) {
      history.close();
      history.manager.discardAllEdits();
    }
  }

  /**
   * Runs a rewrite of the field that leaves its text as it was, as the hymn search does when it
   * fills its list: nothing of it is recorded and the history stays.
   */
  public static void unrecorded(JTextComponent field, Runnable rewrite) {
    if (!(field.getClientProperty(PROPERTY) instanceof FieldUndo history)) {
      rewrite.run();
      return;
    }
    history.close();
    history.paused = true;
    try {
      rewrite.run();
    } finally {
      history.paused = false;
    }
  }

  private void add(UndoableEdit edit) {
    if (paused) {
      return;
    }
    AWTEvent event = EventQueue.getCurrentEvent();
    if (step != null && event != null && event == stepEvent) {
      step.addEdit(edit);
      return;
    }
    close();
    step = new CompoundEdit();
    stepEvent = event;
    step.addEdit(edit);
    manager.addEdit(step);
  }

  /** Ends the step taking edits; an open one cannot be undone. */
  private void close() {
    if (step != null) {
      step.end();
      step = null;
      stepEvent = null;
    }
  }

  private void undo() {
    close();
    if (manager.canUndo()) {
      manager.undo();
    }
  }

  private void redo() {
    close();
    if (manager.canRedo()) {
      manager.redo();
    }
  }
}
