export const environment = {
  production: true,
  // Relative, same-origin -- the production deployment serves the built Angular
  // files and the Spring Boot API from behind the same reverse proxy (Apache/
  // Nginx/IIS, per the spec), so there's no cross-origin call to configure here.
  apiBaseUrl: '',
};
