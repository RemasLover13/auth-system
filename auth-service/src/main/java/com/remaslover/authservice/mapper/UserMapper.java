package com.remaslover.authservice.mapper;

import com.remaslover.authservice.model.dto.response.UserInfoResponse;
import com.remaslover.authservice.model.entity.User;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface UserMapper {


    UserInfoResponse userToUserInfoResponse(User user);
}