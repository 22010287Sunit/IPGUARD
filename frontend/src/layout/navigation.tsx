import type { SvgIconProps } from '@mui/material/SvgIcon';
import type { ComponentType } from 'react';
import DashboardOutlined from '@mui/icons-material/DashboardOutlined';
import FolderOpenOutlined from '@mui/icons-material/FolderOpenOutlined';
import Inventory2Outlined from '@mui/icons-material/Inventory2Outlined';
import GavelOutlined from '@mui/icons-material/GavelOutlined';
import AccountTreeOutlined from '@mui/icons-material/AccountTreeOutlined';
import TimelineOutlined from '@mui/icons-material/TimelineOutlined';
import BalanceOutlined from '@mui/icons-material/BalanceOutlined';
import EventNoteOutlined from '@mui/icons-material/EventNoteOutlined';
import FactCheckOutlined from '@mui/icons-material/FactCheckOutlined';
import NotificationsNoneOutlined from '@mui/icons-material/NotificationsNoneOutlined';
import SettingsOutlined from '@mui/icons-material/SettingsOutlined';

export interface NavigationItem {
  label: string;
  path: string;
  icon: ComponentType<SvgIconProps>;
  adminOnly?: boolean;
}

export const navigationItems: NavigationItem[] = [
  { label: 'Command Center', path: '/command-center', icon: DashboardOutlined },
  { label: 'Portfolios', path: '/portfolios', icon: FolderOpenOutlined },
  { label: 'Products', path: '/products', icon: Inventory2Outlined },
  { label: 'Patents', path: '/patents', icon: GavelOutlined },
  { label: 'Patent Families', path: '/patent-families', icon: AccountTreeOutlined },
  { label: 'Protection Timeline', path: '/protection-timeline', icon: TimelineOutlined },
  { label: 'Legal Matters', path: '/legal-matters', icon: BalanceOutlined },
  { label: 'Tasks and Deadlines', path: '/tasks-deadlines', icon: EventNoteOutlined },
  { label: 'Approvals', path: '/approvals', icon: FactCheckOutlined },
  { label: 'Notifications', path: '/notifications', icon: NotificationsNoneOutlined },
  { label: 'Administration', path: '/administration', icon: SettingsOutlined, adminOnly: true },
];
