"use client";

import { startTransition, useActionState, type FormEvent } from "react";

type FormActionHook = <S>(
  action: (prev: S, formData: FormData) => Promise<S>,
  initialState: S,
) => [S, (formData: FormData) => void, boolean];

/**
 * Like useActionState, but submits through onSubmit so React doesn't clear the
 * form's fields when the server returns a validation error.
 * The action's state type must allow `undefined` (the initial state).
 */
export function useFormAction<S>(action: (prev: S, formData: FormData) => Promise<S>) {
  // React's overloads use Awaited<S>, which TypeScript can't simplify for a generic S.
  const [state, dispatch, pending] = (useActionState as unknown as FormActionHook)(
    action,
    undefined as S,
  );
  const onSubmit = (e: FormEvent<HTMLFormElement>) => {
    e.preventDefault();
    const formData = new FormData(e.currentTarget);
    startTransition(() => dispatch(formData));
  };
  return [state, onSubmit, pending] as const;
}
