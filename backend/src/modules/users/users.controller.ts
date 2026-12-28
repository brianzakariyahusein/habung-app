import { Body, Controller, Delete, Get, Param, Patch, Post, UseGuards } from '@nestjs/common';
import { AuthenticatedUser, CurrentUser } from '../../common/decorators/current-user.decorator';
import { JwtAuthGuard } from '../auth/jwt-auth.guard';
import { CreateDeviceDto, UpdatePreferencesDto, UpdateProfileDto, UpdateReminderPreferenceDto } from './dto/users.dto';
import { UsersService } from './users.service';

@Controller()
@UseGuards(JwtAuthGuard)
export class UsersController {
  constructor(private readonly usersService: UsersService) {}

  @Get('users/me')
  getMe(@CurrentUser() user: AuthenticatedUser) {
    return this.usersService.getMe(user.id);
  }

  @Patch('users/me')
  updateMe(@CurrentUser() user: AuthenticatedUser, @Body() dto: UpdateProfileDto) {
    return this.usersService.updateMe(user.id, dto);
  }

  @Delete('users/me')
  deleteMe(@CurrentUser() user: AuthenticatedUser) {
    return this.usersService.deleteMe(user.id);
  }

  @Get('users/me/preferences')
  getPreferences(@CurrentUser() user: AuthenticatedUser) {
    return this.usersService.getPreferences(user.id);
  }

  @Patch('users/me/preferences')
  updatePreferences(@CurrentUser() user: AuthenticatedUser, @Body() dto: UpdatePreferencesDto) {
    return this.usersService.updatePreferences(user.id, dto);
  }

  @Get('reminders/preferences')
  getReminderPreferences(@CurrentUser() user: AuthenticatedUser) {
    return this.usersService.getReminderPreferences(user.id);
  }

  @Patch('reminders/preferences')
  updateReminderPreference(@CurrentUser() user: AuthenticatedUser, @Body() dto: UpdateReminderPreferenceDto) {
    return this.usersService.updateReminderPreference(user.id, dto);
  }

  @Get('devices')
  listDevices(@CurrentUser() user: AuthenticatedUser) {
    return this.usersService.listDevices(user.id);
  }

  @Post('devices')
  createDevice(@CurrentUser() user: AuthenticatedUser, @Body() dto: CreateDeviceDto) {
    return this.usersService.createDevice(user.id, dto);
  }

  @Delete('devices/:id')
  deleteDevice(@CurrentUser() user: AuthenticatedUser, @Param('id') id: string) {
    return this.usersService.deleteDevice(user.id, id);
  }
}
