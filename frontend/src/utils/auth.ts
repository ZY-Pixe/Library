import { useUserStoreHook } from "@/store/modules/user";
import { isString, isIncludeAllChildren } from "@pureadmin/utils";

export interface DataInfo<T> {
  accessToken: string;
  expires: T;
  refreshToken: string;
  avatar?: string;
  username?: string;
  nickname?: string;
  roles?: string[];
  permissions?: string[];
}

export const userKey = "user-info";
export const TokenKey = "authorized-token";

// Session storage survives reloads and is isolated between browser tabs.
function readSession<T>(key: string): T | null {
  try {
    const value = sessionStorage.getItem(key);
    return value ? JSON.parse(value) as T : null;
  } catch {
    return null;
  }
}

export function getToken(): DataInfo<number> | null {
  return readSession<DataInfo<number>>(TokenKey);
}

export function getUserInfo(): Partial<DataInfo<number>> | null {
  return readSession<Partial<DataInfo<number>>>(userKey);
}

export function setToken(data: DataInfo<number>) {
  const previous = getUserInfo();
  if (data.username && previous?.username !== data.username) {
    sessionStorage.removeItem("async-routes");
  }
  const profile = {
    avatar: data.avatar ?? previous?.avatar ?? "",
    username: data.username ?? previous?.username ?? "",
    nickname: data.nickname ?? previous?.nickname ?? "",
    roles: data.roles ?? previous?.roles ?? [],
    permissions: data.permissions ?? previous?.permissions ?? []
  };
  sessionStorage.setItem(TokenKey, JSON.stringify({
    accessToken: data.accessToken,
    refreshToken: data.refreshToken,
    expires: Number(data.expires)
  }));
  sessionStorage.setItem(userKey, JSON.stringify(profile));
  const store = useUserStoreHook();
  store.SET_AVATAR(profile.avatar);
  store.SET_USERNAME(profile.username);
  store.SET_NICKNAME(profile.nickname);
  store.SET_ROLES(profile.roles);
  store.SET_PERMS(profile.permissions);
}

export function removeToken() {
  sessionStorage.removeItem(TokenKey);
  sessionStorage.removeItem(userKey);
  sessionStorage.removeItem("async-routes");
}

export const formatToken = (token: string): string => "Bearer " + token;

export const hasPerms = (value: string | string[]): boolean => {
  if (!value) return false;
  const { permissions } = useUserStoreHook();
  if (!permissions) return false;
  if (permissions.includes("*:*:*")) return true;
  return isString(value)
    ? permissions.includes(value)
    : isIncludeAllChildren(value, permissions);
};
