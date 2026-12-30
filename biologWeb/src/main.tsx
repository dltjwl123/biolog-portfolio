import React from "react";
import { createRoot } from "react-dom/client";
import { PublicPage } from "./PublicPage";
import { AdminPage } from "./AdminPage";
import "./styles.css";
const root: HTMLElement | null = document.getElementById("root");
if (!root) throw new Error("페이지 루트를 찾을 수 없습니다.");
createRoot(root).render(location.pathname.startsWith("/admin") ? <AdminPage/> : <PublicPage/>);
