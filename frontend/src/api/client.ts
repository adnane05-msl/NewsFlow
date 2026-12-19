import axios from "axios";
import type { Message } from "../types";
export const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || "/api",
  timeout: 20000,
});
export const publish = async (id: string, username: string, content: string) =>
  (
    await api.post<Message>("/articles/" + id + "/comments", {
      username,
      content,
    })
  ).data;
export function errorMessage(e: unknown) {
  const code = axios.isAxiosError(e) ? e.response?.status : 0;
  if (code === 404) return "Page introuvable";
  if (code === 429)
    return "Trop de demandes. Patientez une minute avant de réessayer.";
  if (code === 400) return "Vérifiez les informations saisies.";
  return "Le service est momentanément indisponible.";
}
