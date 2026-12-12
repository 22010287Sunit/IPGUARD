import { createTheme, type ThemeOptions } from '@mui/material/styles';

declare module '@mui/material/styles' {
  interface PaletteColor {
    darker?: string;
  }

  interface SimplePaletteColorOptions {
    darker?: string;
  }
}

const softShadows = Array.from({ length: 25 }, (_, index) => {
  if (index === 0) return 'none';
  if (index === 1) return '0 1px 2px rgba(41, 39, 36, 0.06)';
  if (index === 2) return '0 4px 14px rgba(41, 39, 36, 0.08)';
  return 'none';
}) as unknown as NonNullable<ThemeOptions['shadows']>;

export const theme = createTheme({
  spacing: 8,
  shape: { borderRadius: 4 },
  shadows: softShadows,
  palette: {
    mode: 'light',
    primary: {
      main: '#E87932',
      light: '#FCEBDD',
      dark: '#A94712',
      darker: '#8F3A0F',
      contrastText: '#292724',
    },
    secondary: {
      main: '#66717A',
      light: '#EEF0F1',
      dark: '#4C555D',
      contrastText: '#FFFFFF',
    },
    success: {
      main: '#286348',
      light: '#E8F2EC',
      dark: '#1E4C38',
      contrastText: '#FFFFFF',
    },
    warning: {
      main: '#76520D',
      light: '#F6EFD9',
      dark: '#5C400A',
      contrastText: '#FFFFFF',
    },
    error: {
      main: '#A43D36',
      light: '#F8E9E7',
      dark: '#812D28',
      contrastText: '#FFFFFF',
    },
    info: {
      main: '#315E75',
      light: '#E8F0F3',
      dark: '#23485C',
      contrastText: '#FFFFFF',
    },
    background: {
      default: '#F7F6F2',
      paper: '#FFFFFF',
    },
    text: {
      primary: '#292724',
      secondary: '#625E58',
    },
    divider: '#E5E0D7',
    action: {
      hover: '#F1EEE8',
      selected: '#FCEBDD',
      focus: 'rgba(232, 121, 50, 0.22)',
    },
  },
  typography: {
    fontFamily: 'Inter, -apple-system, "Segoe UI", Roboto, Arial, sans-serif',
    fontWeightRegular: 400,
    fontWeightMedium: 500,
    fontWeightBold: 600,
    h1: { fontSize: '2.5rem', lineHeight: 1.15, fontWeight: 600, letterSpacing: '-0.035em' },
    h2: { fontSize: '2.125rem', lineHeight: 1.18, fontWeight: 600, letterSpacing: '-0.03em' },
    h3: { fontSize: '1.75rem', lineHeight: 1.25, fontWeight: 600, letterSpacing: '-0.025em' },
    h4: { fontSize: 'clamp(1.65rem, 3vw, 2rem)', lineHeight: 1.25, fontWeight: 600, letterSpacing: '-0.025em' },
    h5: { fontSize: '1.35rem', lineHeight: 1.3, fontWeight: 600, letterSpacing: '-0.02em' },
    h6: { fontSize: '1.125rem', lineHeight: 1.4, fontWeight: 600 },
    subtitle1: { fontSize: '1rem', lineHeight: 1.5, fontWeight: 500 },
    subtitle2: { fontSize: '0.875rem', lineHeight: 1.45, fontWeight: 600 },
    body1: { fontSize: '1rem', lineHeight: 1.6, fontWeight: 400 },
    body2: { fontSize: '0.875rem', lineHeight: 1.55, fontWeight: 400 },
    caption: { fontSize: '0.75rem', lineHeight: 1.45, fontWeight: 400 },
    overline: { fontSize: '0.6875rem', lineHeight: 1.5, fontWeight: 600, letterSpacing: '0.1em' },
    button: { fontSize: '0.875rem', fontWeight: 600, textTransform: 'none' },
  },
  components: {
    MuiCssBaseline: {
      styleOverrides: (currentTheme) => ({
        body: { backgroundColor: currentTheme.palette.background.default },
        'a:focus-visible, button:focus-visible, [role="button"]:focus-visible': {
          outline: `3px solid ${currentTheme.palette.primary.main}`,
          outlineOffset: 2,
          boxShadow: `0 0 0 5px ${currentTheme.palette.background.paper}, 0 0 0 6px ${currentTheme.palette.primary.dark}`,
        },
      }),
    },
    MuiButton: {
      styleOverrides: {
        root: ({ theme: currentTheme }) => ({
          borderRadius: Number(currentTheme.shape.borderRadius) * 2,
          minHeight: 40,
          '&.MuiButton-contained': {
            boxShadow: 'none',
            '&:hover': { boxShadow: 'none' },
          },
          '&.Mui-focusVisible': {
            outline: `3px solid ${currentTheme.palette.primary.main}`,
            outlineOffset: 2,
            boxShadow: `0 0 0 5px ${currentTheme.palette.background.paper}, 0 0 0 6px ${currentTheme.palette.primary.dark}`,
          },
          '&.MuiButton-containedPrimary': {
            color: currentTheme.palette.common.white,
            backgroundColor: currentTheme.palette.primary.dark,
            '&:hover': { backgroundColor: currentTheme.palette.primary.darker },
          },
          '&.MuiButton-textPrimary, &.MuiButton-outlinedPrimary': {
            color: currentTheme.palette.text.primary,
          },
          '&.MuiButton-outlinedPrimary': {
            borderColor: currentTheme.palette.divider,
            '&:hover': { borderColor: currentTheme.palette.text.secondary, backgroundColor: currentTheme.palette.action.hover },
          },
        }),
      },
    },
    MuiCard: {
      styleOverrides: {
        root: ({ theme: currentTheme }) => ({
          borderRadius: Number(currentTheme.shape.borderRadius) * 3,
          borderColor: currentTheme.palette.divider,
          boxShadow: currentTheme.shadows[1],
        }),
      },
    },
    MuiPaper: {
      styleOverrides: {
        root: ({ theme: currentTheme }) => ({
          backgroundImage: 'none',
          backgroundColor: currentTheme.palette.background.paper,
          borderColor: currentTheme.palette.divider,
        }),
        outlined: ({ theme: currentTheme }) => ({ borderColor: currentTheme.palette.divider }),
        elevation1: ({ theme: currentTheme }) => ({ boxShadow: currentTheme.shadows[1] }),
        elevation2: ({ theme: currentTheme }) => ({ boxShadow: currentTheme.shadows[2] }),
      },
    },
    MuiDrawer: {
      styleOverrides: {
        paper: ({ theme: currentTheme }) => ({
          backgroundColor: currentTheme.palette.background.paper,
          color: currentTheme.palette.text.primary,
          borderColor: currentTheme.palette.divider,
        }),
      },
    },
    MuiAppBar: {
      styleOverrides: {
        root: ({ theme: currentTheme }) => ({
          backgroundColor: currentTheme.palette.background.paper,
          color: currentTheme.palette.text.primary,
          borderBottom: `1px solid ${currentTheme.palette.divider}`,
          boxShadow: 'none',
        }),
      },
    },
    MuiTextField: {
      styleOverrides: {
        root: ({ theme: currentTheme }) => ({
          '& .MuiInputLabel-root': { color: currentTheme.palette.text.secondary },
          '& .MuiInputLabel-root.Mui-focused': { color: currentTheme.palette.primary.dark },
        }),
      },
    },
    MuiOutlinedInput: {
      styleOverrides: {
        root: ({ theme: currentTheme }) => ({
          borderRadius: Number(currentTheme.shape.borderRadius) * 2,
          backgroundColor: currentTheme.palette.background.paper,
          '& .MuiOutlinedInput-notchedOutline': { borderColor: currentTheme.palette.divider },
          '&:hover .MuiOutlinedInput-notchedOutline': { borderColor: currentTheme.palette.text.secondary },
          '&.Mui-focused': {
            outline: `3px solid ${currentTheme.palette.primary.main}`,
            outlineOffset: 2,
            boxShadow: `0 0 0 5px ${currentTheme.palette.background.paper}, 0 0 0 6px ${currentTheme.palette.primary.dark}`,
            '& .MuiOutlinedInput-notchedOutline': { borderColor: currentTheme.palette.primary.dark, borderWidth: 1 },
          },
        }),
      },
    },
    MuiListItemButton: {
      styleOverrides: {
        root: ({ theme: currentTheme }) => ({
          position: 'relative',
          borderRadius: Number(currentTheme.shape.borderRadius) * 2,
          color: currentTheme.palette.text.secondary,
          '&.Mui-selected': {
            color: currentTheme.palette.text.primary,
            backgroundColor: currentTheme.palette.primary.light,
            fontWeight: 600,
            '&::before': {
              content: '""',
              position: 'absolute',
              top: 7,
              bottom: 7,
              left: 0,
              width: 3,
              borderRadius: currentTheme.shape.borderRadius,
              backgroundColor: currentTheme.palette.primary.main,
            },
            '& .MuiListItemIcon-root': { color: currentTheme.palette.primary.dark },
          },
          '&.Mui-selected:hover': { backgroundColor: currentTheme.palette.primary.light },
          '&.Mui-focusVisible': {
            outline: `3px solid ${currentTheme.palette.primary.main}`,
            outlineOffset: 2,
            boxShadow: `0 0 0 5px ${currentTheme.palette.background.paper}, 0 0 0 6px ${currentTheme.palette.primary.dark}`,
          },
        }),
      },
    },
    MuiChip: {
      styleOverrides: {
        root: ({ theme: currentTheme }) => ({
          borderRadius: 999,
          fontWeight: 500,
          '&.MuiChip-outlined': { borderColor: currentTheme.palette.divider },
          '&.MuiChip-colorPrimary.MuiChip-filled': { color: currentTheme.palette.primary.contrastText },
        }),
        icon: { color: 'inherit' },
      },
    },
    MuiTableCell: {
      styleOverrides: {
        root: ({ theme: currentTheme }) => ({
          borderBottomColor: currentTheme.palette.divider,
          color: currentTheme.palette.text.primary,
          fontSize: '0.875rem',
          paddingTop: currentTheme.spacing(1.5),
          paddingBottom: currentTheme.spacing(1.5),
        }),
        head: ({ theme: currentTheme }) => ({
          backgroundColor: currentTheme.palette.background.default,
          color: currentTheme.palette.text.primary,
          fontWeight: 600,
        }),
      },
    },
    MuiDialog: {
      styleOverrides: {
        paper: ({ theme: currentTheme }) => ({
          backgroundColor: currentTheme.palette.background.paper,
          border: `1px solid ${currentTheme.palette.divider}`,
          borderRadius: Number(currentTheme.shape.borderRadius) * 4,
          boxShadow: currentTheme.shadows[2],
        }),
      },
    },
    MuiAlert: {
      styleOverrides: {
        root: ({ theme: currentTheme }) => ({
          borderRadius: Number(currentTheme.shape.borderRadius) * 3,
          '&.MuiAlert-standardInfo, &.MuiAlert-outlinedInfo': {
            color: currentTheme.palette.info.dark,
            backgroundColor: currentTheme.palette.info.light,
            borderColor: currentTheme.palette.info.main,
          },
          '&.MuiAlert-standardWarning, &.MuiAlert-outlinedWarning': {
            color: currentTheme.palette.warning.dark,
            backgroundColor: currentTheme.palette.warning.light,
            borderColor: currentTheme.palette.warning.main,
          },
          '&.MuiAlert-standardSuccess, &.MuiAlert-outlinedSuccess': {
            color: currentTheme.palette.success.dark,
            backgroundColor: currentTheme.palette.success.light,
            borderColor: currentTheme.palette.success.main,
          },
          '&.MuiAlert-standardError, &.MuiAlert-outlinedError': {
            color: currentTheme.palette.error.dark,
            backgroundColor: currentTheme.palette.error.light,
            borderColor: currentTheme.palette.error.main,
          },
          '&.MuiAlert-filledInfo': { backgroundColor: currentTheme.palette.info.main, color: currentTheme.palette.info.contrastText },
          '&.MuiAlert-filledWarning': { backgroundColor: currentTheme.palette.warning.main, color: currentTheme.palette.warning.contrastText },
          '&.MuiAlert-filledSuccess': { backgroundColor: currentTheme.palette.success.main, color: currentTheme.palette.success.contrastText },
          '&.MuiAlert-filledError': { backgroundColor: currentTheme.palette.error.main, color: currentTheme.palette.error.contrastText },
        }),
      },
    },
  },
});
