export const environment = {
  production: false,
  // ng serve (localhost:4200) and the Spring Boot API (forwarded on localhost:8082
  // by VS Code when 8081 is occupied on the host) are two different origins in dev.
  apiBaseUrl: 'http://localhost:8082',
};
