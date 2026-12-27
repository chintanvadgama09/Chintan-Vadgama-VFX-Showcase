// Shared app context. main.js fills in the functions; views read state from here.
export const app = {
  state: { txns: [], own: [], trips: [], people: [], settings: {}, status: "", user: null, mode: null },
  A: null, // aggregates from data.compute()
  store: null,
  fb: null, // firebase module when configured
  openTxn: () => {},
  pendingJoin: () => {},
  go: (path) => { location.hash = "#/" + path; },
  setTheme: () => {},
  signIn: () => {},
  signOut: () => {},
  loadSample: () => {},
};
