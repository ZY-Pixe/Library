import { http } from "@/utils/http";
import { storageLocal } from "@pureadmin/utils";

/** 登录 / 刷新令牌返回体，与后端 LoginVO、Result 对齐（code=200 为成功） */
export type UserResult = {
  code: number;
  message: string;
  data: {
    /** 用户ID */
    userId: number;
    /** 头像 */
    avatar: string;
    /** 用户名 */
    username: string;
    /** 昵称 */
    nickname: string;
    /** 角色编码列表（RBAC 五表联表查出） */
    roles: Array<string>;
    /** 权限编码列表（用于菜单与按钮级鉴权） */
    permissions: Array<string>;
    /** `token` */
    accessToken: string;
    /** 刷新令牌，本项目与 accessToken 同值 */
    refreshToken: string;
    /** `accessToken` 的过期时间（毫秒时间戳） */
    expires: number;
  };
};

/** 刷新令牌返回体（后端复用 LoginVO） */
export type RefreshTokenResult = UserResult;

export type UserInfo = {
  /** 头像 */
  avatar: string;
  /** 用户名 */
  username: string;
  /** 昵称 */
  nickname: string;
  /** 邮箱 */
  email: string;
  /** 联系电话 */
  phone: string;
  /** 简介 */
  description: string;
};

export type UserInfoResult = {
  code: number;
  message: string;
  data: UserInfo;
};

type ResultTable = {
  code: number;
  message: string;
  data?: {
    /** 列表数据 */
    list: Array<any>;
    /** 总条目数 */
    total?: number;
    /** 每页显示条目个数 */
    pageSize?: number;
    /** 当前页数 */
    currentPage?: number;
  };
};

/** 登录（真实后端接口，不再走 mock） */
export const getLogin = (data?: object) => {
  return http.request<UserResult>("post", "/api/auth/login", { data });
};

/** 刷新`token` */
export const refreshTokenApi = (data?: object) => {
  return http.request<RefreshTokenResult>("post", "/api/auth/refresh-token", {
    data
  });
};

/**
 * 获取当前登录用户。
 * 登录时已把真实用户信息写入 localStorage 的 user-info，这里直接读取，
 * 避免在 api/user.ts 里反向依赖 store 造成循环引用。
 */
export const getMine = (): Promise<UserInfoResult> => {
  const info = storageLocal().getItem<{
    avatar?: string;
    username?: string;
    nickname?: string;
  }>("user-info");
  return Promise.resolve({
    code: 200,
    message: "操作成功",
    data: {
      avatar: info?.avatar ?? "",
      username: info?.username ?? "",
      nickname: info?.nickname ?? "",
      email: "",
      phone: "",
      description: ""
    }
  });
};

/** 账户设置-个人安全日志（后端暂未提供该接口，返回空列表避免 404） */
export const getMineLogs = (): Promise<ResultTable> => {
  return Promise.resolve({
    code: 200,
    message: "操作成功",
    data: { list: [], total: 0, pageSize: 10, currentPage: 1 }
  });
};
