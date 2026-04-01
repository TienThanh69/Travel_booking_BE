package com.example.smart_booking_system.service;

import com.example.smart_booking_system.dto.BookingResponseDTO;
import com.example.smart_booking_system.dto.request.BookingRequestDTO;
import com.example.smart_booking_system.entity.Booking;
import com.example.smart_booking_system.entity.Property;
import com.example.smart_booking_system.entity.Room;
import com.example.smart_booking_system.entity.User;
import com.example.smart_booking_system.enums.PropertyType;
import com.example.smart_booking_system.enums.RoomCategory;
import com.example.smart_booking_system.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class BookingServiceTest {
    @Mock
    private UserRepository userRepo;
    @Mock private PropertyRepository propertyRepo;
    @Mock private RoomRepository roomRepo;
    @Mock private BookingRepository bookingRepo;
    @Mock private PaymentRepository paymentRepo;
    @Mock private EmailService emailService;
    @Mock private NotificationService notificationService;
    @Mock private RatingRepository ratingRepository;

    @InjectMocks
    private BookingService bookingService;

    private User mockUser;
    private Property mockHotel;
    private Property mockVilla;
    private Room mockRoom;
    private BookingRequestDTO request;

    @BeforeEach
    void setUp() {
        // Mock User
        mockUser = new User();
        mockUser.setUserId("user-123");
        mockUser.setFullName("Nguyen Van A");
        mockUser.setEmail("test@gmail.com");

        // Mock Hotel & Room
        mockHotel = new Property();
        mockHotel.setPropertyId(1);
        mockHotel.setPropertyType(PropertyType.HOTEL);
        mockHotel.setOwner(mockUser);

        mockRoom = new Room();
        mockRoom.setRoomId(101);
        mockRoom.setCapacity(2);
        mockRoom.setPricePerNight(new BigDecimal("100000"));
        mockRoom.setWeekendPrice(new BigDecimal("150000"));
        mockRoom.setProperty(mockHotel);

        // Mock Villa
        mockVilla = new Property();
        mockVilla.setPropertyId(2);
        mockVilla.setPropertyType(PropertyType.VILLA);
        mockVilla.setOwner(mockUser);

        // Default valid request
        request = new BookingRequestDTO();
        request.setUserId("user-123");
        request.setPropertyId(1);
        request.setRoomId(101);
        request.setGuestCount(2);
        request.setCheckInDate(LocalDate.of(2026, 3, 23)); // Thứ 2
        request.setCheckOutDate(LocalDate.of(2026, 3, 24)); // Thứ 3
        request.setBookingForSelf(true);
    }

    // --- 1. THÀNH CÔNG: Đặt HOTEL (Ngày thường) ---
    @Test
    void createBooking_Success_Hotel_Weekday() {
        when(userRepo.findById(anyString())).thenReturn(Optional.of(mockUser));
        when(propertyRepo.findById(1)).thenReturn(Optional.of(mockHotel));
        when(roomRepo.findById(101)).thenReturn(Optional.of(mockRoom));
        when(bookingRepo.findConfirmedOverlappingByRoomId(anyInt(), any(), any())).thenReturn(Collections.emptyList());
        when(ratingRepository.existsByBookingId_BookingId(anyInt())).thenReturn(false);

        BookingResponseDTO response = bookingService.createBooking(request);

        assertNotNull(response);
        assertEquals(new BigDecimal("100000"), response.getTotalPrice()); // 1 đêm thường
        verify(bookingRepo).save(any());
    }

    // --- 2. THÀNH CÔNG: Đặt VILLA (Cho người khác + Cuối tuần) ---
    @Test
    void createBooking_Success_Villa_Weekend_ForOthers() {
        request.setPropertyId(2);
        request.setRoomId(null); // Villa không cần roomId trong request
        request.setBookingForSelf(false);
        request.setContactName("Guest B");
        request.setContactPhone("0987654321");
        request.setCheckInDate(LocalDate.of(2026, 3, 28)); // Thứ 7
        request.setCheckOutDate(LocalDate.of(2026, 3, 29)); // Chủ Nhật

        when(userRepo.findById(anyString())).thenReturn(Optional.of(mockUser));
        when(propertyRepo.findById(2)).thenReturn(Optional.of(mockVilla));
        // Villa dùng findByPropertyIdAndCategory
        when(roomRepo.findByPropertyIdAndCategory(eq(2), eq(RoomCategory.WHOLE))).thenReturn(Optional.of(mockRoom));
        when(bookingRepo.findConfirmedOverlappingByRoomId(anyInt(), any(), any())).thenReturn(Collections.emptyList());

        BookingResponseDTO response = bookingService.createBooking(request);

        assertEquals(new BigDecimal("150000"), response.getTotalPrice()); // Giá cuối tuần
        assertEquals("Guest B", response.getUser().getFullName()); // Trả về info khách đi thuê
        verify(emailService).sendPaymentReminderEmail(any(), any(), any(), any());
    }

    // --- 3. THẤT BẠI: User không tồn tại ---
    @Test
    void createBooking_Fail_UserNotFound() {
        when(userRepo.findById("wrong-id")).thenReturn(Optional.empty());
        request.setUserId("wrong-id");

        RuntimeException ex = assertThrows(RuntimeException.class, () -> bookingService.createBooking(request));
        assertTrue(ex.getMessage().contains("User not found"));
    }

    // --- 4. THẤT BẠI: Villa nhưng lại gửi kèm roomId ---
    @Test
    void createBooking_Fail_VillaWithRoomId() {
        request.setPropertyId(2);
        request.setRoomId(101); // Sai logic: Villa đặt nguyên căn, ko gửi roomId lẻ
        when(userRepo.findById(anyString())).thenReturn(Optional.of(mockUser));
        when(propertyRepo.findById(2)).thenReturn(Optional.of(mockVilla));

        RuntimeException ex = assertThrows(RuntimeException.class, () -> bookingService.createBooking(request));
        assertEquals("Do not send roomId for Villa/Homestay. Booking is always the WHOLE room.", ex.getMessage());
    }

    // --- 5. THẤT BẠI: Quá số người (Guest Capacity) ---
    @Test
    void createBooking_Fail_ExceedCapacity() {
        request.setGuestCount(10); // Room chỉ chứa 2
        when(userRepo.findById(anyString())).thenReturn(Optional.of(mockUser));
        when(propertyRepo.findById(1)).thenReturn(Optional.of(mockHotel));
        when(roomRepo.findById(101)).thenReturn(Optional.of(mockRoom));

        RuntimeException ex = assertThrows(RuntimeException.class, () -> bookingService.createBooking(request));
        assertEquals("guestCount exceeds room capacity", ex.getMessage());
    }

    // --- 6. THẤT BẠI: Trùng lịch (Overlapping) ---
    @Test
    void createBooking_Fail_DateOverlapping() {
        when(userRepo.findById(anyString())).thenReturn(Optional.of(mockUser));
        when(propertyRepo.findById(1)).thenReturn(Optional.of(mockHotel));
        when(roomRepo.findById(101)).thenReturn(Optional.of(mockRoom));
        // Giả lập đã có booking khác trong thời gian này
        when(bookingRepo.findConfirmedOverlappingByRoomId(anyInt(), any(), any()))
                .thenReturn(List.of(new Booking()));

        RuntimeException ex = assertThrows(RuntimeException.class, () -> bookingService.createBooking(request));
        assertEquals("Room is already booked in the selected dates", ex.getMessage());
    }
}
