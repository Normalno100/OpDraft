package ru.opdraft.core.lifecycle;

/** Событие (действие), инициирующее переход конечного автомата {@link ru.opdraft.core.model.BlankStatus}. */
public enum BlankAction {
    SAVE_OPERATIONS,
    VERIFY_PASSED,
    VERIFY_FAILED,
    SUBMIT,
    SUBMIT_FAILED,
    APPROVE,
    REJECT,
    CANCEL,
    START_EXECUTION,
    COMPLETE
}
