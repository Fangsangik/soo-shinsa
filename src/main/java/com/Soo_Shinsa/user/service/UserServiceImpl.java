package com.Soo_Shinsa.user.service;

import com.Soo_Shinsa.auth.*;
import com.Soo_Shinsa.auth.dto.JwtAuthResponseDto;
import com.Soo_Shinsa.auth.dto.RefreshTokenRequestDto;
import com.Soo_Shinsa.constant.AuthenticationScheme;
import com.Soo_Shinsa.constant.GradeType;
import com.Soo_Shinsa.constant.Role;
import com.Soo_Shinsa.constant.UserStatus;
import com.Soo_Shinsa.exception.*;
import com.Soo_Shinsa.user.dto.*;
import com.Soo_Shinsa.user.model.Grade;
import com.Soo_Shinsa.user.model.User;
import com.Soo_Shinsa.user.model.UserGrade;
import com.Soo_Shinsa.user.repository.GradeRepository;
import com.Soo_Shinsa.user.repository.UserGradeRepository;
import com.Soo_Shinsa.user.repository.UserRepository;
import com.Soo_Shinsa.utils.ResponseMessage;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import static com.Soo_Shinsa.exception.ErrorCode.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;
    private final GradeRepository gradeRepository;
    private final UserGradeRepository userGradeRepository;
    private final AuthenticationManager authenticationManager;
    private final PasswordEncoder passwordEncoder;
    private final JwtProvider jwtProvider;
    private final JwtAccessTokenService jwtAccessTokenService;
    @org.springframework.beans.factory.annotation.Value("${jwt.idle-millis:1800000}")
    private long idleMillis;
    /** 관리자 셀프 가입 허용 여부. 로컬 시드(seed-local.py)용으로만 켠다. 기본은 거절 */
    @org.springframework.beans.factory.annotation.Value("${app.signup.allow-admin:false}")
    private boolean allowAdminSignup;
    private final JwtRefreshTokenService jwtRefreshTokenService;
    private final UserDetailsServiceImp userDetailsService;
    private final JwtBlackListService jwtBlackListService;

    @Transactional
    @Override
    public UserResponseDto create(SignInRequestDto dto) {
        //검증
        //중복체크
        userRepository.findByEmail(dto.getEmail()).ifPresent(existing -> {
            throw new DuplicatedException(existing.getStatus() == UserStatus.DELETED ? EMAIL_DELETED : EMAIL_EXIST);
        });

        if (dto.getRole() == Role.ADMIN && !allowAdminSignup) {
            throw new NoAuthorizedException(ADMIN_SIGNUP_FORBIDDEN);
        }

        //user 생성
        User user = dto.toEntity(passwordEncoder.encode(dto.getPassword()));

        //customer 경우 customer grade 생성
        if (user.getRole().equals(Role.CUSTOMER)) {
            user.updateUserGrade(createNewUserGrade());
        }

        //저장
        userRepository.save(user);

        return new UserResponseDto(user);
    }

    @Transactional
    @Override
    public JwtAuthResponseDto login(LoginRequestDto dto) {
        //사용자 확인
        User user = userRepository.findByEmailOrElseThrow(dto.getEmail());

        if (user.getStatus().equals(UserStatus.DELETED)) {
            throw new NoAuthorizedException(DELETED_USER);
        }

        //비밀번호 확인
        if (!passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            throw new NoAuthorizedException(WRONG_PASSWORD);
        }

        //인증 객체를 저장
        Authentication auth = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        dto.getEmail(),
                        dto.getPassword()
                )
        );

        //security context에 저장

        UserDetailsImp userDetails = (UserDetailsImp) auth.getPrincipal();
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());

        SecurityContextHolder.getContext().setAuthentication(authentication);


        //토큰 생성
        String accessToken = jwtProvider.generateToken(authentication);
        String refreshToken = jwtProvider.generateRefreshToken(user.getEmail());
        Long refreshTokenExpiration = jwtProvider.getRefreshExpiryMillis();

        jwtAccessTokenService.saveAccessToken(accessToken, user.getEmail(), idleMillis); // 슬라이딩 세션: 활동마다 필터가 연장

        return new JwtAuthResponseDto(AuthenticationScheme.BEARER.getName(), refreshToken, refreshTokenExpiration, accessToken, user.getEmail());
    }

    @Override
    public UserDetailResponseDto getUser(User user) {
        return new UserDetailResponseDto(userRepository.findByIdOrElseThrow(user.getUserId())); // principal 은 클레임만 담고 있음
    }

    @Transactional
    @Override
    public UserDetailResponseDto updateUser(User user, UserUpdateRequestDto userUpdateRequestDto) {
        //user 검증
        User userById = userRepository.findByIdOrElseThrow(user.getUserId());
        if (!passwordEncoder.matches(userUpdateRequestDto.getOldPassword(), userById.getPassword())) {
            throw new NoAuthorizedException(WRONG_PASSWORD);
        }

        //user 업데이트
        userById.update(userUpdateRequestDto);
        userById.updatePassword(passwordEncoder.encode(userUpdateRequestDto.getNewPassword()));

        return new UserDetailResponseDto(userById);

    }


    @Transactional
    public void logout(HttpServletRequest request) {
        // SecurityContextHolder에서 인증 정보 가져오기
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();

        if (authentication == null || !(authentication.getPrincipal() instanceof UserDetailsImp)) {
            log.warn("로그아웃 실패: 인증 정보 없음");
            throw new RuntimeException(ResponseMessage.AUTHENTICATION_REQUIRED);
        }

        UserDetailsImp userDetailsImp = (UserDetailsImp) authentication.getPrincipal();
        log.info("로그아웃 요청: 사용자 이메일 = {}", userDetailsImp.getUsername());

        // 헤더에서 Authorization 토큰 가져오기
        String token = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (token == null || !token.startsWith("Bearer ")) {
            log.warn("로그아웃 실패: 유효하지 않은 토큰");
            throw new RuntimeException(ResponseMessage.INVALID_TOKEN);
        }

        token = token.substring(7).trim(); // "Bearer " 제거

        // 블랙리스트 추가 및 토큰 삭제
        jwtBlackListService.addBlackList(token, jwtProvider.getExpiryMillis());
        jwtAccessTokenService.deleteAccessToken(token);
        jwtRefreshTokenService.deleteRefreshToken(userDetailsImp.getUsername());

        log.info("사용자 로그아웃 성공: {}", userDetailsImp.getUsername());
    }

    @Transactional
    @Override
    public JwtAuthResponseDto refreshAccessToken(RefreshTokenRequestDto requestDto) {
        String refreshToken = requestDto.getRefreshToken();
        String email;
        try {
            email = jwtProvider.getUsername(refreshToken);  // username 대신 email 사용
        } catch (io.jsonwebtoken.JwtException | IllegalArgumentException e) { // 만료·위조·빈 토큰 → 500 대신 400
            throw new InvalidInputException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
        String storedRefreshToken = jwtRefreshTokenService.getRefreshToken(email);

        if (!refreshToken.equals(storedRefreshToken)) {
            throw new InvalidInputException(ErrorCode.INVALID_REFRESH_TOKEN);
        }

        // 새로운 Access Token 생성
        String newAccessToken = jwtProvider.generateTokenBy(email, jwtProvider.getExpiryMillis());

        // Redis에 Access Token 저장
        jwtAccessTokenService.saveAccessToken(newAccessToken, email, idleMillis);

        // SecurityContext에 새로운 인증 정보 반영
        UserDetails userDetails = userDetailsService.loadUserByUsername(email);
        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                userDetails, null, userDetails.getAuthorities()
        );

        SecurityContextHolder.getContext().setAuthentication(authentication);

        // 새 Access Token 포함한 응답 생성
        return JwtAuthResponseDto.builder()
                .tokenAuthScheme(AuthenticationScheme.BEARER.getName())
                .refreshToken(refreshToken)
                .refreshTokenExpiration(jwtProvider.getRefreshExpiryMillis())
                .accessToken(newAccessToken)
                .email(email)
                .build();
    }

    @Transactional
    @Override
    public void leave(String password, User principal, String accessToken) {
        User user = userRepository.findByIdOrElseThrow(principal.getUserId());
        //비밀번호 확인
        if (!passwordEncoder.matches(password, user.getPassword())) {
            throw new NoAuthorizedException(WRONG_PASSWORD);
        }

        //탈퇴
        user.delete();
        userRepository.save(user);

        // 필터는 DB 를 보지 않으므로(클레임만으로 주체 생성) 탈퇴 후에도 토큰이 살아 있다 → 로그아웃과 같은 방식으로 폐기
        if (accessToken != null) {
            jwtBlackListService.addBlackList(accessToken, jwtProvider.remainingMillis(accessToken));
            jwtAccessTokenService.deleteAccessToken(accessToken);
        }
        jwtRefreshTokenService.deleteRefreshToken(user.getEmail());
    }

    private UserGrade createNewUserGrade() {
        // Grade 검증
        Grade grade = gradeRepository.findByName(GradeType.ROOKIE)
                .orElseThrow(() -> new NotFoundException(WRONG_REQUEST));

        // UserGrade 생성
        UserGrade userGrade = new UserGrade(grade);

        // 저장
        userGradeRepository.save(userGrade);
        return userGrade;
    }
}
