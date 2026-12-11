import { createSlice } from "@reduxjs/toolkit";

const initialState = {
  login:null,
  logout:null,
  success: null,
  error: null,
  report: null,
  menu :null,
};

const notificationSlice = createSlice({
  name: "notification",
  initialState,
  reducers: {
    showSuccess: (state, action) => {
      state.success = action.payload || "Action successful!";
    },
    showError: (state, action) => {
      state.error = action.payload || "Something went wrong!";
    },
    showReport: (state, action) => {
      state.report = action.payload || "Report sent!";
    },
    clearSuccess: (state) => {
      state.success = null;
    },
    clearError: (state) => {
      state.error = null;
    },
    clearReport: (state) => {
      state.report = null;
    },
    showLogin: (state, action) => {
      state.login = action.payload || "Success";
    },
    showLogout: (state, action) => {
      state.logout = action.payload || "Success";
    },
    clearLogin: (state)=> {
      state.login = null;
    },
    clearLogout: (state) => {
      state.logout = null;
    },
    showMenu: (state, action) => {
      state.menu = action.payload || "Success";
    },
    clearMenu: (state) => {
      state.menu = null;
    },
  },
});

export const {
  showSuccess,
  showError,
  showReport,
  clearSuccess,
  clearError,
  clearReport,
  showLogin,
  showLogout,
  clearLogin,
  clearLogout,
  showMenu,
  clearMenu
} = notificationSlice.actions;

export default notificationSlice.reducer;
