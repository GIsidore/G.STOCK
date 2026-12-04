/**
 * Production : le frontend est servi par le meme serveur que l'API.
 * Une surcharge runtime permet de pointer vers une autre adresse sans recompiler.
 */
export const environment = {
  production: true,
  apiUrl: (window as unknown as { __GSTOCK_API_URL__?: string }).__GSTOCK_API_URL__ ?? '/api',
};
