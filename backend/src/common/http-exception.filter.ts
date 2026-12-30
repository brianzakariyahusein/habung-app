import {
  ArgumentsHost,
  Catch,
  ExceptionFilter,
  HttpException,
  HttpStatus,
  Logger,
} from '@nestjs/common';
import { Request, Response } from 'express';
import { serializeJsonValue } from './bigint-serializer.interceptor';
import { ApiError } from './errors';
import type { LogsService } from '../modules/logs/logs.service';

@Catch()
export class HttpExceptionFilter implements ExceptionFilter {
  private readonly logger = new Logger(HttpExceptionFilter.name);

  constructor(private readonly logs?: LogsService) {}

  catch(exception: unknown, host: ArgumentsHost): void {
    const ctx = host.switchToHttp();
    const response = ctx.getResponse<Response>();
    const request = ctx.getRequest<Request & { user?: { id?: string } }>();
    const errorStatus = exception instanceof HttpException ? exception.getStatus() : HttpStatus.INTERNAL_SERVER_ERROR;
    const errorPath = request.path ?? '';
    const errorCategory = errorPath.startsWith('/v1/ingestions') ? 'INGESTION'
      : errorPath.startsWith('/v1/integrations') ? 'INTEGRATION'
      : errorPath.startsWith('/v1/auth') ? 'AUTH'
      : errorPath.startsWith('/v1/admin') ? 'ADMIN'
      : 'API';
    void this.logs?.record({
      level: 'ERROR',
      category: errorCategory,
      action: `${request.method} ${errorPath}`,
      message: exception instanceof Error ? exception.message : 'Request failed',
      userId: request.user?.id ?? null,
      statusCode: errorStatus,
      meta: { method: request.method, path: errorPath },
    });

    if (exception instanceof ApiError) {
      response.status(exception.getStatus()).json({
        error: {
          code: exception.code,
          message: this.messageOf(exception),
          ...(exception.details !== undefined
            ? { details: serializeJsonValue(exception.details) }
            : {}),
        },
      });
      return;
    }

    if (exception instanceof HttpException) {
      const status = exception.getStatus();
      const payload = exception.getResponse() as unknown;
      const isValidation = status === HttpStatus.BAD_REQUEST;
      const messages = this.extractMessages(payload);
      const code = isValidation ? 'VALIDATION_ERROR' : this.defaultCode(status);
      response.status(status).json({
        error: {
          code,
          message: isValidation ? 'Request validation failed' : messages[0] ?? exception.message,
          ...(isValidation && messages.length > 0 ? { details: messages } : {}),
        },
      });
      return;
    }

    this.logger.error(
      `Unhandled error on ${request.method} ${request.path}: ${
        exception instanceof Error ? exception.message : 'unknown error'
      }`,
    );
    response.status(HttpStatus.INTERNAL_SERVER_ERROR).json({
      error: { code: 'INTERNAL_ERROR', message: 'Unexpected server error' },
    });
  }

  private messageOf(exception: ApiError): string {
    const payload = exception.getResponse() as { error?: { message?: string } };
    return payload?.error?.message ?? exception.message;
  }

  private extractMessages(payload: unknown): string[] {
    if (typeof payload === 'string') return [payload];
    if (payload && typeof payload === 'object') {
      const message = (payload as { message?: unknown }).message;
      if (Array.isArray(message)) return message.map(String);
      if (typeof message === 'string') return [message];
    }
    return [];
  }

  private defaultCode(status: number): string {
    switch (status) {
      case HttpStatus.UNAUTHORIZED:
        return 'UNAUTHORIZED';
      case HttpStatus.FORBIDDEN:
        return 'FORBIDDEN';
      case HttpStatus.NOT_FOUND:
        return 'NOT_FOUND';
      case HttpStatus.CONFLICT:
        return 'CONFLICT';
      case HttpStatus.TOO_MANY_REQUESTS:
        return 'RATE_LIMITED';
      case HttpStatus.PAYLOAD_TOO_LARGE:
        return 'PAYLOAD_TOO_LARGE';
      default:
        return 'HTTP_ERROR';
    }
  }
}
