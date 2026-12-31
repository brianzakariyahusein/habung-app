import { CallHandler, ExecutionContext, Injectable, NestInterceptor } from '@nestjs/common';
import { Observable, tap } from 'rxjs';
import { LogsService } from './logs.service';

const SKIP_PREFIXES = ['/v1/health', '/v1/admin/logs'];
const SLOW_GET_MS = 1000;

function categoryFor(path: string): string {
  if (path.startsWith('/v1/ingestions')) return 'INGESTION';
  if (path.startsWith('/v1/integrations')) return 'INTEGRATION';
  if (path.startsWith('/v1/auth')) return 'AUTH';
  if (path.startsWith('/v1/users')) return 'USER';
  if (path.startsWith('/v1/admin')) return 'ADMIN';
  return 'API';
}

@Injectable()
export class ApiLoggingInterceptor implements NestInterceptor {
  constructor(private readonly logs: LogsService) {}

  intercept(context: ExecutionContext, next: CallHandler): Observable<unknown> {
    const http = context.switchToHttp();
    const request = http.getRequest<{
      method?: string;
      originalUrl?: string;
      path?: string;
      user?: { id?: string; email?: string };
      headers?: Record<string, unknown>;
    }>();
    const path = (request.originalUrl ?? request.path ?? '').split('?')[0];
    if (request.method === 'OPTIONS' || SKIP_PREFIXES.some((prefix) => path.startsWith(prefix))) {
      return next.handle();
    }
    const startedAt = Date.now();
    return next.handle().pipe(
      tap({
        next: () => {
          const response = http.getResponse<{ statusCode?: number }>();
          const statusCode = response.statusCode ?? 200;
          const durationMs = Date.now() - startedAt;
          const method = request.method ?? 'GET';
          const isRead = method === 'GET' || method === 'HEAD';
          if (isRead && statusCode < 400 && durationMs < SLOW_GET_MS) return;
          const level = statusCode >= 400 ? 'WARNING' : 'SUCCESS';
          void this.logs.record({
            level,
            category: categoryFor(path),
            action: `${request.method ?? 'GET'} ${path}`,
            message: `${request.method ?? 'GET'} ${path} -> ${statusCode} (${durationMs} ms)`,
            userId: request.user?.id ?? null,
            statusCode,
            durationMs,
            meta: {
              method: request.method,
              path,
              userEmail: request.user?.email ?? null,
            },
          });
        },
      }),
    );
  }
}

