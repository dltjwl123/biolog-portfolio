export function createHookHarness() {
  const slots = [];
  let index = 0;
  const focus = [];
  const effects = [];
  const react = {
    useRef(value) {
      const slot = index++;
      if (!(slot in slots)) slots[slot] = { current: value };
      return slots[slot];
    },
    useState(value) {
      const slot = index++;
      if (!(slot in slots)) slots[slot] = typeof value === "function" ? value() : value;
      return [slots[slot], (next) => {
        slots[slot] = typeof next === "function" ? next(slots[slot]) : next;
      }];
    },
    useCallback: (callback) => callback,
    useMemo: (callback) => callback(),
    useEffect: (callback) => effects.push(callback),
  };
  return { react, focus, effects, render(component) {
    index = 0;
    focus.length = effects.length = 0;
    return component();
  } };
}

export function findNode(tree, predicate) {
  if (!tree || typeof tree !== "object") return null;
  if (Array.isArray(tree)) {
    for (const child of tree) {
      const found = findNode(child, predicate);
      if (found) return found;
    }
    return null;
  }
  if (predicate(tree)) return tree;
  return findNode(tree.props?.children, predicate);
}

export function deferred() {
  let resolve;
  let reject;
  const promise = new Promise((done, fail) => { resolve = done; reject = fail; });
  return { promise, resolve, reject };
}

export const flush = () => new Promise((resolve) => setImmediate(resolve));
