export const environment = {
  production: false,
  // ng serve (localhost:4200) and the Spring Boot API (localhost:8081,
  // see application.yml) are two different origins in dev -- this needs the
  // backend's CORS configuration to actually allow the browser to call it.
  apiBaseUrl: 'http://localhost:8081',
};
