import { http } from "@/utils/http";
import type { ApiResult, PageResult } from "./types";

/** 用户列表项 */
export interface UserVO {
  userId: number;
  username: string;
  nickname: string;
  college?: string;
  major?: string;
  className?: string;
  avatar?: string;
  /** 状态：1=启用 0=禁用 */
  status: number;
  lastLoginAt?: string;
  createdAt: string;
  /** 角色编码列表 */
  roleCodes: string[];
  /** 角色名称列表 */
  roleNames: string[];
}

/** 角色 */
export interface RoleVO {
  roleId: number;
  roleCode: string;
  roleName: string;
  description?: string;
  status: number;
}

/** 用户查询条件 */
export interface UserQuery {
  keyword?: string;
  college?: string;
  major?: string;
  className?: string;
  status?: number;
  roleCode?: string;
}

/** 新增 / 修改用户入参 */
export interface UserSaveRequest {
  username: string;
  nickname: string;
  college?: string;
  major?: string;
  className?: string;
  avatar?: string;
  status: number;
  password?: string;
  roleCodes: string[];
}

/** 用户操作日志（只读） */
export interface UserOperationLog {
  id: number;
  operateTime: string;
  operation: string;
}

/** 学院 / 专业 / 班级 级联字典项 */
export interface DictionaryVO {
  id: number;
  name: string;
  children: DictionaryVO[];
}

/** Excel 导入结果 */
export interface UserImportResult {
  successCount: number;
  failCount: number;
  failMessages: string[];
}

/** 用户分页列表 */
export const getUserPage = (
  params: UserQuery & { pageNum: number; pageSize: number }
) => {
  return http.get<ApiResult<PageResult<UserVO>>>("/api/users", { params });
};

/** 全部角色（分配角色下拉） */
export const getRoleList = () => {
  return http.get<ApiResult<RoleVO[]>>("/api/users/roles");
};

/** 学院 -> 专业 -> 班级 级联字典树 */
export const getDictionaryTree = () => {
  return http.get<ApiResult<DictionaryVO[]>>("/api/dictionaries/tree");
};

/** 用户详情 */
export const getUserDetail = (userId: number) => {
  return http.get<ApiResult<UserVO>>(`/api/users/${userId}`);
};

/** 新增用户 */
export const createUser = (data: UserSaveRequest) => {
  return http.post<ApiResult<UserVO>>("/api/users", { data });
};

/** 修改用户 */
export const updateUser = (userId: number, data: UserSaveRequest) => {
  return http.put<ApiResult<UserVO>>(`/api/users/${userId}`, { data });
};

/** 删除用户（逻辑删除） */
export const deleteUser = (userId: number) => {
  return http.delete<ApiResult<void>>(`/api/users/${userId}`);
};

/** 分页查询用户操作日志（只读，无删除 / 修改接口） */
export const getOperationLogs = (params: {
  pageNum: number;
  pageSize: number;
}) => {
  return http.get<ApiResult<PageResult<UserOperationLog>>>(
    "/api/user-operation-logs",
    { params }
  );
};

/** 批量删除用户 */
export const batchDeleteUsers = (userIds: number[]) => {
  return http.delete<ApiResult<number>>("/api/users/batch", { data: userIds });
};

/** 重置密码为初始密码 */
export const resetUserPassword = (userId: number) => {
  return http.post<ApiResult<void>>(`/api/users/${userId}/reset-password`);
};

/**
 * Excel 批量导入用户。
 *
 * <p>用 FormData 传文件，后端用 EasyExcel 解析。</p>
 */
export const importUsersFromExcel = (file: File) => {
  const formData = new FormData();
  formData.append("file", file);
  return http.post<ApiResult<UserImportResult>>("/api/users/import", {
    data: formData,
    headers: { "Content-Type": "multipart/form-data" }
  });
};
