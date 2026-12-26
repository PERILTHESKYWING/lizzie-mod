/** Lizzie's own training code, made from the desktop's (mobile/logic). It loads with the first tool. */
let loading = null;

export function logic() {
  loading ||= import('../logic/logic.js').catch((error) => {
    loading = null;
    throw error;
  });
  return loading;
}
