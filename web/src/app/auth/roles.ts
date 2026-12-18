export type Role = 'DRIVER' | 'STATION_ADMIN' | 'SUPER_ADMIN';

export const ROLES: readonly Role[] = ['DRIVER', 'STATION_ADMIN', 'SUPER_ADMIN'];

export const ROLE_LABEL: Record<Role, string> = {
  DRIVER: 'Driver',
  STATION_ADMIN: 'Station Admin',
  SUPER_ADMIN: 'Super Admin',
};

export const ROLE_HOME: Record<Role, string> = {
  DRIVER: '/map',
  STATION_ADMIN: '/my-stations',
  SUPER_ADMIN: '/admin/accounts',
};

export function isRole(value: unknown): value is Role {
  return ROLES.includes(value as Role);
}
