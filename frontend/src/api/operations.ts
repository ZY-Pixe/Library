import { http } from "@/utils/http";
import type { ApiResult } from "./types";

export const listOperations = (resource: string) =>
  http.get<ApiResult<Record<string, any>[]>>(`/api/operations/${resource}`);
export const actOperations = (action: string, data: Record<string, unknown>) =>
  http.post<ApiResult<Record<string, any>>>(`/api/operations/${action}`, { data });
export const getOperationRules = (skipErrorPage = false) =>
  http.get<ApiResult<Record<string, number>>>("/api/operations/rules", {}, { skipErrorPage });
